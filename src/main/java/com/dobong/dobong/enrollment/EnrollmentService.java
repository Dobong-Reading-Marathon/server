package com.dobong.dobong.enrollment;

import com.dobong.dobong.auth.LoginIds;
import com.dobong.dobong.common.ApiException;
import com.dobong.dobong.common.FixedWindowRateLimiter;
import com.dobong.dobong.enrollment.dto.EnrollmentResponse;
import com.dobong.dobong.enrollment.dto.FamilyInfo;
import com.dobong.dobong.round.Course;
import com.dobong.dobong.round.CourseRepository;
import com.dobong.dobong.round.Round;
import com.dobong.dobong.round.RoundService;
import com.dobong.dobong.user.User;
import com.dobong.dobong.user.UserRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * [F-0205] 회차 참가 신청, [F-0202] 코스 변경, [F-0203] 가족 풀코스
 *
 * userId는 항상 로그인 토큰에서 받은 값만 사용 (컨트롤러의 principal.userId()).
 * "오늘"은 한국 날짜 (TimeConfig의 Clock).
 *
 * 가족 풀코스 (12/21 도서관 답변, 12/23 결정)
 * - 대표로 신청하거나, 대표의 아이디와 이름을 적어 구성원으로 신청
 * - 대표 확인에 실패하면 이유를 나누지 않고 같은 오류 (가입 여부·참가 여부를 알아낼 수 없게)
 * - 대표 확인은 회원마다 시도 횟수 제한
 * - 대표 행을 잠그고 인원·역할을 확인 (동시에 신청하거나 대표가 코스를 바꿔도 꼬이지 않게)
 * - 완주는 개인별 판정 그대로. 가족 합산 없음
 */
@Slf4j
@Service
public class EnrollmentService {

	private final EnrollmentRepository enrollmentRepository;
	private final EnrollmentCourseChangeRepository courseChangeRepository;
	private final CourseRepository courseRepository;
	private final RoundService roundService;
	private final UserRepository userRepository;
	private final FamilyQueryRepository familyQueryRepository;
	private final FamilyProperties familyProperties;
	private final FixedWindowRateLimiter leaderCheckLimiter;
	private final Clock clock;

	public EnrollmentService(EnrollmentRepository enrollmentRepository,
			EnrollmentCourseChangeRepository courseChangeRepository, CourseRepository courseRepository,
			RoundService roundService, UserRepository userRepository, FamilyQueryRepository familyQueryRepository,
			FamilyProperties familyProperties, Clock clock) {
		this.enrollmentRepository = enrollmentRepository;
		this.courseChangeRepository = courseChangeRepository;
		this.courseRepository = courseRepository;
		this.roundService = roundService;
		this.userRepository = userRepository;
		this.familyQueryRepository = familyQueryRepository;
		this.familyProperties = familyProperties;
		this.leaderCheckLimiter = new FixedWindowRateLimiter(familyProperties.leaderCheckLimit(),
				familyProperties.leaderCheckWindow(), clock);
		this.clock = clock;
	}

	// 가족 역할과 대표 연결. 가족 코스가 아니면 NONE
	private record FamilyLink(FamilyRole role, Long leaderEnrollmentId) {
		static final FamilyLink NONE = new FamilyLink(null, null);
	}

	@Transactional
	public EnrollmentResponse enroll(Long userId, Long courseId, FamilyChoice family) {
		Course course = courseRepository.findById(courseId)
				.orElseThrow(() -> ApiException.notFound("COURSE_NOT_FOUND", "코스를 찾을 수 없습니다."));
		Round round = course.getRound();

		if (!round.isApplyOpen(LocalDate.now(clock))) {
			throw ApiException.badRequest("APPLY_CLOSED", "참가 신청 기간이 아닙니다.");
		}
		if (enrollmentRepository.existsByUserIdAndRoundId(userId, round.getId())) {
			throw alreadyEnrolled();
		}
		FamilyLink link = resolveFamily(userId, course, family);

		Enrollment enrollment = Enrollment.create(userId, course, clock.instant());
		enrollment.setFamily(link.role(), link.leaderEnrollmentId());
		Enrollment saved;
		try {
			// 바로 INSERT해서 동시에 두 번 누른 경우도 여기서 잡음 (DB UNIQUE)
			saved = enrollmentRepository.saveAndFlush(enrollment);
		} catch (DataIntegrityViolationException e) {
			throw alreadyEnrolled();
		}

		// 개인정보 없이 id만 기록
		log.info("참가 신청 userId={} roundId={} courseId={} familyRole={} leaderEnrollmentId={}", userId,
				round.getId(), course.getId(), link.role(), link.leaderEnrollmentId());
		return response(saved);
	}

	/**
	 * [F-0805] 관리자가 방문 신청서로 참가 등록
	 *
	 * - 회차·기간 검사는 부르는 쪽(OfflineRegistrationService)에서. 신청 기간이 지나도 운영 중이면 등록 가능
	 * - 가족 구성원은 대표의 참가 id로 연결. 같은 회차·같은 가족 코스·대표 역할·인원은 앱과 같게 검사
	 * - 관리자는 참가자 정보를 이미 볼 수 있어 이름 확인·시도 횟수 제한은 두지 않음
	 */
	@Transactional
	public Enrollment enrollByAdmin(Long userId, Course course, FamilyRole role, Long leaderEnrollmentId) {
		Round round = course.getRound();
		if (enrollmentRepository.existsByUserIdAndRoundId(userId, round.getId())) {
			throw alreadyEnrolled();
		}
		FamilyLink link = resolveFamilyByAdmin(userId, course, role, leaderEnrollmentId);

		Enrollment enrollment = Enrollment.create(userId, course, clock.instant());
		enrollment.setFamily(link.role(), link.leaderEnrollmentId());
		try {
			return enrollmentRepository.saveAndFlush(enrollment);
		} catch (DataIntegrityViolationException e) {
			throw alreadyEnrolled();
		}
	}

	// 현재 회차(F-0201 규칙)의 내 참가. 신청 안 했으면 빈 값
	@Transactional(readOnly = true)
	public Optional<EnrollmentResponse> current(Long userId) {
		Round round = roundService.findCurrentRound()
				.orElseThrow(() -> ApiException.notFound("ROUND_NOT_FOUND", "진행 중인 회차가 없습니다."));
		return enrollmentRepository.findByUserIdAndRoundId(userId, round.getId())
				.map(this::response);
	}

	/**
	 * [F-0202] 코스 변경, [F-0203] 가족 역할·대표 변경
	 *
	 * - 신청 기간에만, 같은 회차의 코스로만. 횟수 제한 없음
	 * - 완주가 확정된 참가는 변경 불가
	 * - 코스와 가족 연결이 지금과 같으면 아무것도 바꾸지 않음 (두 번 눌러도 안전)
	 * - 구성원이 있는 대표는 다른 코스나 구성원으로 바꿀 수 없음
	 * - 행을 잠가 동시에 두 번 바꿔도 이력이 꼬이지 않게 함
	 */
	@Transactional
	public EnrollmentResponse changeCourse(Long userId, Long enrollmentId, Long courseId, FamilyChoice family) {
		Enrollment enrollment = enrollmentRepository.findMineForUpdate(enrollmentId, userId)
				.orElseThrow(() -> ApiException.notFound("ENROLLMENT_NOT_FOUND", "참가 신청을 찾을 수 없습니다."));
		Course course = courseRepository.findById(courseId)
				.orElseThrow(() -> ApiException.notFound("COURSE_NOT_FOUND", "코스를 찾을 수 없습니다."));
		Round round = enrollment.getRound();

		if (!course.getRound().getId().equals(round.getId())) {
			throw ApiException.badRequest("COURSE_NOT_IN_ROUND", "이 회차의 코스가 아닙니다.");
		}
		if (enrollment.isCompleted()) {
			throw ApiException.conflict("ENROLLMENT_COMPLETED", "완주가 확정되어 코스를 바꿀 수 없습니다.");
		}
		if (!round.isApplyOpen(LocalDate.now(clock))) {
			throw ApiException.badRequest("APPLY_CLOSED", "참가 신청 기간에만 코스를 바꿀 수 있습니다.");
		}
		Long fromCourseId = enrollment.getCourse().getId();
		boolean sameCourse = fromCourseId.equals(course.getId());

		// 지금 대표로 그대로 있는 경우는 확인할 것이 없음
		if (sameCourse && course.isFamily() && enrollment.getFamilyRole() == FamilyRole.LEADER
				&& family.role() == FamilyRole.LEADER) {
			return response(enrollment);
		}
		FamilyLink link = resolveFamily(userId, course, family);
		if (sameCourse && link.role() == enrollment.getFamilyRole()
				&& Objects.equals(link.leaderEnrollmentId(), enrollment.getFamilyLeaderEnrollmentId())) {
			return response(enrollment);
		}
		if (enrollment.getFamilyRole() == FamilyRole.LEADER && link.role() != FamilyRole.LEADER
				&& enrollmentRepository.countByFamilyLeaderEnrollmentId(enrollment.getId()) > 0) {
			throw ApiException.conflict("FAMILY_HAS_MEMBERS",
					"가족 구성원이 있는 대표는 다른 코스나 구성원으로 바꿀 수 없습니다. 구성원이 먼저 다른 코스로 바꿔야 합니다.");
		}

		if (!sameCourse) {
			enrollment.changeCourse(course);
		}
		enrollment.setFamily(link.role(), link.leaderEnrollmentId());
		enrollmentRepository.saveAndFlush(enrollment);
		if (!sameCourse) {
			courseChangeRepository.save(EnrollmentCourseChange.of(enrollment.getId(), fromCourseId, course.getId(),
					clock.instant()));
		}

		log.info("코스 변경 userId={} enrollmentId={} fromCourseId={} toCourseId={} familyRole={} leaderEnrollmentId={}",
				userId, enrollment.getId(), fromCourseId, course.getId(), link.role(), link.leaderEnrollmentId());
		return response(enrollment);
	}

	/**
	 * 가족 코스면 역할과 대표를 확인. 가족 코스가 아니면 가족 칸은 무시
	 *
	 * 구성원: 대표 아이디·이름이 맞고, 대표가 같은 회차·같은 코스에 대표로 신청했고, 인원이 남아 있어야 함
	 */
	private FamilyLink resolveFamily(Long userId, Course course, FamilyChoice family) {
		if (!course.isFamily()) {
			return FamilyLink.NONE;
		}
		if (family.role() == null) {
			throw ApiException.badRequest("FAMILY_ROLE_REQUIRED", "가족 풀코스는 대표 또는 구성원으로 신청해 주세요.");
		}
		if (family.role() == FamilyRole.LEADER) {
			return new FamilyLink(FamilyRole.LEADER, null);
		}
		if (isBlank(family.leaderLoginId()) || isBlank(family.leaderName())) {
			throw ApiException.badRequest("FAMILY_LEADER_REQUIRED", "대표자의 아이디와 이름을 입력해 주세요.");
		}
		// 아이디를 바꿔 가며 가입 여부를 알아내지 못하게 시도 횟수 제한 (성공도 셈)
		if (!leaderCheckLimiter.tryAcquire("user:" + userId)) {
			throw ApiException.tooManyRequests("TOO_MANY_REQUESTS", "대표자 확인을 너무 많이 시도했습니다. 잠시 후 다시 시도해 주세요.");
		}

		String loginId = LoginIds.normalizeForLookup(family.leaderLoginId());
		User leaderUser = loginId.isEmpty() ? null : userRepository.findByLoginId(loginId).orElse(null);
		if (leaderUser == null || leaderUser.getId().equals(userId)
				|| !leaderUser.getName().equals(family.leaderName().strip())) {
			throw leaderNotFound();
		}
		Enrollment leader = enrollmentRepository.findByUserIdAndRoundIdForUpdate(leaderUser.getId(),
				course.getRound().getId()).orElseThrow(EnrollmentService::leaderNotFound);
		if (!leader.getCourse().getId().equals(course.getId()) || leader.getFamilyRole() != FamilyRole.LEADER) {
			throw leaderNotFound();
		}

		checkFamilySize(userId, course, leader);
		return new FamilyLink(FamilyRole.MEMBER, leader.getId());
	}

	// 관리자 등록용 가족 확인 (F-0805). 대표는 참가 id로 고름
	private FamilyLink resolveFamilyByAdmin(Long userId, Course course, FamilyRole role, Long leaderEnrollmentId) {
		if (!course.isFamily()) {
			return FamilyLink.NONE;
		}
		if (role == null) {
			throw ApiException.badRequest("FAMILY_ROLE_REQUIRED", "가족 풀코스는 대표 또는 구성원으로 등록해 주세요.");
		}
		if (role == FamilyRole.LEADER) {
			return new FamilyLink(FamilyRole.LEADER, null);
		}
		if (leaderEnrollmentId == null) {
			throw ApiException.badRequest("FAMILY_LEADER_REQUIRED", "가족 대표의 참가를 선택해 주세요.");
		}
		Enrollment leader = enrollmentRepository.findByIdForUpdate(leaderEnrollmentId)
				.orElseThrow(EnrollmentService::leaderNotSelectable);
		if (!leader.getCourse().getId().equals(course.getId()) || leader.getFamilyRole() != FamilyRole.LEADER
				|| leader.getUserId().equals(userId)) {
			throw leaderNotSelectable();
		}
		checkFamilySize(userId, course, leader);
		return new FamilyLink(FamilyRole.MEMBER, leader.getId());
	}

	// 대표 행을 잠근 뒤 세므로 동시에 들어와도 최대 인원을 넘지 않음. 이미 이 대표의 구성원이면 나는 빼고 셈
	private void checkFamilySize(Long userId, Course course, Enrollment leader) {
		long members = enrollmentRepository.countByFamilyLeaderEnrollmentId(leader.getId());
		boolean alreadyMember = enrollmentRepository.findByUserIdAndRoundId(userId, course.getRound().getId())
				.map(e -> leader.getId().equals(e.getFamilyLeaderEnrollmentId())).orElse(false);
		long sizeAfter = 1 + members + (alreadyMember ? 0 : 1);
		if (sizeAfter > familyProperties.maxSize()) {
			throw ApiException.conflict("FAMILY_FULL",
					"가족 인원이 다 찼습니다. 대표 포함 " + familyProperties.maxSize() + "명까지 함께할 수 있습니다.");
		}
	}

	// 응답에 가족 정보 붙이기. 가족끼리는 이름만
	private EnrollmentResponse response(Enrollment e) {
		return EnrollmentResponse.from(e, familyInfo(e));
	}

	private FamilyInfo familyInfo(Enrollment e) {
		if (e.getFamilyRole() == null) {
			return null;
		}
		int maxSize = familyProperties.maxSize();
		if (e.getFamilyRole() == FamilyRole.MEMBER && e.getFamilyLeaderEnrollmentId() == null) {
			return new FamilyInfo(FamilyRole.MEMBER, null, List.of(), 1, maxSize, true);
		}
		long leaderId = e.getFamilyRole() == FamilyRole.LEADER ? e.getId() : e.getFamilyLeaderEnrollmentId();
		String leaderName = familyQueryRepository.nameOf(leaderId).orElse(null);
		List<String> members = familyQueryRepository.memberNames(leaderId);
		return new FamilyInfo(e.getFamilyRole(), leaderName, members, 1 + members.size(), maxSize, false);
	}

	private static boolean isBlank(String value) {
		return value == null || value.isBlank();
	}

	private static ApiException leaderNotFound() {
		return ApiException.badRequest("FAMILY_LEADER_NOT_FOUND",
				"대표자 정보를 확인해 주세요. 아이디와 이름이 맞는지, 대표가 같은 가족 풀코스에 대표로 신청했는지 확인해 주세요.");
	}

	private static ApiException leaderNotSelectable() {
		return ApiException.badRequest("FAMILY_LEADER_NOT_FOUND",
				"대표로 고를 수 없는 참가입니다. 같은 회차·같은 가족 풀코스에 대표로 신청한 참가인지 확인해 주세요.");
	}

	private static ApiException alreadyEnrolled() {
		return ApiException.conflict("ALREADY_ENROLLED", "이미 이 회차에 참가 신청했습니다.");
	}
}
