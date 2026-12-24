package com.dobong.dobong.offline;

import com.dobong.dobong.admin.PasswordResetProperties;
import com.dobong.dobong.admin.PasswordResetService;
import com.dobong.dobong.auth.LoginIds;
import com.dobong.dobong.auth.PasswordPolicy;
import com.dobong.dobong.common.ApiException;
import com.dobong.dobong.common.PersonNames;
import com.dobong.dobong.common.PhoneNumbers;
import com.dobong.dobong.enrollment.Enrollment;
import com.dobong.dobong.enrollment.EnrollmentService;
import com.dobong.dobong.enrollment.FamilyRole;
import com.dobong.dobong.offline.dto.ExistingMemberEnrollRequest;
import com.dobong.dobong.offline.dto.OfflineEnrollmentResponse;
import com.dobong.dobong.offline.dto.OfflineRegistrationRequest;
import com.dobong.dobong.privacy.PrivacyPolicyService;
import com.dobong.dobong.round.Course;
import com.dobong.dobong.round.CourseRepository;
import com.dobong.dobong.round.Round;
import com.dobong.dobong.round.RoundRepository;
import com.dobong.dobong.user.User;
import com.dobong.dobong.user.UserRepository;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * [F-0805] 오프라인 접수자 등록
 *
 * - 관리자가 방문 신청서를 보고 회원 생성 + 참가 신청을 한 번에 (회원 생성과 참가가 한 트랜잭션. 참가가 실패하면 회원도 만들지 않음)
 * - 이미 가입한 사람은 전화번호 + 이름으로 찾아 참가만 등록
 * - 서면 동의·만 19세 이상 확인은 관리자가 하고, 누가 등록했는지 users.registered_by_admin_id에 남김. 생년월일은 받지 않음
 * - 회차 운영이 끝나기 전이면 신청 기간이 지나도 등록 가능 (방문 접수가 늦는 경우)
 * - 임시 비밀번호는 비밀번호 초기화(F-0105)와 같은 규칙·유효 기간. 응답에서 한 번만 보여 줌
 * - 로그에는 adminId, userId, enrollmentId만 (이름, 전화번호, 대출회원번호, 임시 비밀번호는 남기지 않음)
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OfflineRegistrationService {

	static final String USER_NOT_FOUND_MESSAGE = "전화번호와 이름이 일치하는 회원이 없습니다.";
	// 자동 아이디: reader + 숫자 6자리 (dobong으로 시작하는 아이디는 금지라 쓰지 않음)
	static final String AUTO_LOGIN_ID_PREFIX = "reader";
	private static final String LOGIN_ID_UNIQUE_CONSTRAINT = "users_login_id_key";
	private static final SecureRandom RANDOM = new SecureRandom();

	private final UserRepository userRepository;
	private final RoundRepository roundRepository;
	private final CourseRepository courseRepository;
	private final EnrollmentService enrollmentService;
	private final PrivacyPolicyService privacyPolicyService;
	private final PasswordEncoder passwordEncoder;
	private final PasswordResetProperties passwordResetProperties;
	private final Clock clock;

	/** 새 회원 등록 + 참가 신청 */
	@Transactional
	public OfflineEnrollmentResponse register(Long adminId, long roundId, OfflineRegistrationRequest request) {
		Course course = courseInOpenRound(roundId, request.courseId());
		requireChecked(request.writtenConsentConfirmed(), "서면 동의를 받은 신청서만 등록할 수 있습니다.");
		requireChecked(request.adultConfirmed(), "만 19세 이상만 등록할 수 있습니다.");

		String phone = PhoneNumbers.normalizeOrNull(request.phone());
		if (phone == null) {
			throw ApiException.badRequest("INVALID_PHONE", "휴대폰 번호 형식이 올바르지 않습니다.");
		}
		boolean autoLoginId = request.loginId() == null || request.loginId().isBlank();
		String loginId = autoLoginId ? generateLoginId() : LoginIds.normalizeAndValidate(request.loginId());
		boolean directPassword = request.temporaryPassword() != null && !request.temporaryPassword().isEmpty();
		String temporaryPassword;
		if (directPassword) {
			PasswordPolicy.validate(request.temporaryPassword(), phone);
			temporaryPassword = request.temporaryPassword();
		} else {
			temporaryPassword = PasswordResetService.generate(phone);
		}

		if (userRepository.existsByLoginId(loginId)) {
			throw loginIdTaken();
		}
		if (userRepository.existsByPhone(phone)) {
			throw alreadyRegistered();
		}

		Instant now = clock.instant();
		Instant expiresAt = now.plus(passwordResetProperties.tempPasswordValidity());
		User user = User.createByAdmin(loginId, request.name().strip(), phone, passwordEncoder.encode(temporaryPassword),
				request.loanMemberNo().strip(), privacyPolicyService.currentConsentFormVersion(), expiresAt, adminId, now);
		try {
			userRepository.saveAndFlush(user);
		} catch (DataIntegrityViolationException e) {
			// 위 중복 확인 직후 같은 아이디나 번호로 동시에 가입한 경우
			throw isLoginIdConflict(e) ? loginIdTaken() : alreadyRegistered();
		}

		Enrollment enrollment = enrollmentService.enrollByAdmin(user.getId(), course, request.familyRole(),
				request.familyLeaderEnrollmentId());

		log.info("오프라인 접수 등록 adminId={} userId={} enrollmentId={} autoLoginId={} directPassword={}", adminId,
				user.getId(), enrollment.getId(), autoLoginId, directPassword);
		return response(user, enrollment, temporaryPassword, expiresAt);
	}

	/** 기존 회원 참가 등록 */
	@Transactional
	public OfflineEnrollmentResponse enrollExisting(Long adminId, long roundId, ExistingMemberEnrollRequest request) {
		Course course = courseInOpenRound(roundId, request.courseId());
		requireChecked(request.adultConfirmed(), "만 19세 이상만 등록할 수 있습니다.");

		String phone = PhoneNumbers.normalizeOrNull(request.phone());
		// 번호가 없는 경우와 이름이 다른 경우를 구분하지 않음
		User user = (phone == null ? null : userRepository.findByPhone(phone).orElse(null));
		if (user == null || !PersonNames.same(user.getName(), request.name())) {
			throw ApiException.notFound("USER_NOT_FOUND", USER_NOT_FOUND_MESSAGE);
		}
		String loanMemberNo = request.loanMemberNo() == null || request.loanMemberNo().isBlank()
				? null : request.loanMemberNo().strip();
		if (user.getLoanMemberNo() == null && loanMemberNo == null) {
			throw ApiException.badRequest("LOAN_MEMBER_NO_REQUIRED",
					"이 회원은 대출회원번호가 없습니다. 신청서의 대출회원번호를 입력해 주세요.");
		}

		Enrollment enrollment = enrollmentService.enrollByAdmin(user.getId(), course, request.familyRole(),
				request.familyLeaderEnrollmentId());
		user.completeByAdmin(loanMemberNo, clock.instant());
		userRepository.saveAndFlush(user);

		log.info("기존 회원 참가 등록 adminId={} userId={} enrollmentId={}", adminId, user.getId(), enrollment.getId());
		return response(user, enrollment, null, null);
	}

	// 회차가 있고 운영이 끝나지 않았으며, 코스가 그 회차의 코스인지
	private Course courseInOpenRound(long roundId, Long courseId) {
		Round round = roundRepository.findById(roundId)
				.orElseThrow(() -> ApiException.notFound("ROUND_NOT_FOUND", "회차를 찾을 수 없습니다."));
		if (round.isEnded(LocalDate.now(clock))) {
			throw ApiException.conflict("ROUND_ENDED", "운영이 끝난 회차에는 등록할 수 없습니다.");
		}
		Course course = courseRepository.findById(courseId)
				.orElseThrow(() -> ApiException.notFound("COURSE_NOT_FOUND", "코스를 찾을 수 없습니다."));
		if (!course.getRound().getId().equals(round.getId())) {
			throw ApiException.badRequest("COURSE_NOT_IN_ROUND", "이 회차의 코스가 아닙니다.");
		}
		return course;
	}

	// 요청 검사에서 먼저 400, 여기는 한 번 더 확인
	private static void requireChecked(Boolean checked, String message) {
		if (!Boolean.TRUE.equals(checked)) {
			throw ApiException.badRequest("INVALID_INPUT", message);
		}
	}

	// reader + 숫자 6자리. 이미 있으면 다시 만듦
	private String generateLoginId() {
		for (int i = 0; i < 20; i++) {
			String candidate = AUTO_LOGIN_ID_PREFIX + String.format("%06d", RANDOM.nextInt(1_000_000));
			if (!userRepository.existsByLoginId(candidate)) {
				return candidate;
			}
		}
		throw new IllegalStateException("아이디를 만들지 못했습니다.");
	}

	private static OfflineEnrollmentResponse response(User user, Enrollment enrollment, String temporaryPassword,
			Instant expiresAt) {
		Course course = enrollment.getCourse();
		FamilyRole role = enrollment.getFamilyRole();
		return new OfflineEnrollmentResponse(user.getId(), user.getLoginId(), user.getName(), enrollment.getId(),
				course.getRound().getId(), course.getId(), course.getName(), role,
				enrollment.getFamilyLeaderEnrollmentId(), temporaryPassword, expiresAt);
	}

	private static boolean isLoginIdConflict(DataIntegrityViolationException e) {
		String message = NestedExceptionUtils.getMostSpecificCause(e).getMessage();
		return message != null && message.contains(LOGIN_ID_UNIQUE_CONSTRAINT);
	}

	private static ApiException loginIdTaken() {
		return ApiException.conflict("LOGIN_ID_TAKEN", "이미 사용 중인 아이디입니다. 다른 아이디를 입력하거나 비워 두세요.");
	}

	private static ApiException alreadyRegistered() {
		return ApiException.conflict("PHONE_ALREADY_REGISTERED",
				"이미 가입된 전화번호입니다. 기존 회원 참가 등록으로 진행해 주세요.");
	}
}
