package com.dobong.dobong.round;

import com.dobong.dobong.common.ApiException;
import com.dobong.dobong.round.dto.AdminCourseItem;
import com.dobong.dobong.round.dto.AdminRoundDetail;
import com.dobong.dobong.round.dto.AdminRoundItem;
import com.dobong.dobong.round.dto.CourseCreateRequest;
import com.dobong.dobong.round.dto.CourseUpdateRequest;
import com.dobong.dobong.round.dto.RoundCreateRequest;
import com.dobong.dobong.round.dto.AwardText;
import com.dobong.dobong.round.dto.RoundUpdateRequest;
import java.time.Clock;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * [F-0806] 회차 관리 (관리자)
 *
 * - 회차 선택 목록: 최근 회차 먼저, 참가자 앱의 현재 회차에 current 표시
 * - 새 회차 만들기: 회차 + 코스 기준을 한 트랜잭션으로 저장. 하나라도 틀리면 아무것도 저장하지 않음
 * - 한 해에 회차 하나. 회차 번호는 1로 저장 (화면은 "2027 회차"처럼 연도만)
 * - 날짜: 운영 시작 ≤ 운영 종료, 신청 시작 ≤ 신청 마감, 신청 마감 ≤ 운영 종료 (DB도 V17에서 검사)
 * - 만든 회차의 기간·시상 안내 수정, 코스 추가·수정·삭제 (11/17 미팅 요청 12/20 결정, 시상 안내는 F-0204 12/21 결정)
 *   - 끝난 회차(운영 종료일이 지남)는 수정 불가
 *   - 신청자가 있는 코스: 이름·기준·순서는 수정 가능, 가족 여부 변경·삭제는 불가
 *   - 코스 변경 이력에 남은 코스도 삭제 불가, 마지막 코스는 삭제 불가
 *   - 같은 회차의 코스 수정은 회차 행을 잠가 차례대로 처리
 * - 회차 삭제, 연도 변경은 없음
 * - 모든 관리자 가능. 누가 바꿨는지 로그에 adminId
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AdminRoundService {

	static final int ROUND_NO = 1;
	static final int MAX_COURSES = 20;

	private final RoundRepository roundRepository;
	private final CourseRepository courseRepository;
	private final RoundService roundService;
	private final Clock clock;

	@Transactional(readOnly = true)
	public List<AdminRoundItem> list() {
		Long currentId = roundService.findCurrentRound().map(Round::getId).orElse(null);
		return roundRepository.findAllByOrderByYearDescRoundNoDesc().stream()
				.map(r -> AdminRoundItem.from(r, r.getId().equals(currentId)))
				.toList();
	}

	@Transactional(readOnly = true)
	public AdminRoundDetail detail(Long roundId) {
		Round round = roundRepository.findById(roundId).orElseThrow(AdminRoundService::roundNotFound);
		return toDetail(round);
	}

	@Transactional
	public AdminRoundDetail create(Long adminId, RoundCreateRequest req) {
		validateDates(req.startDate(), req.endDate(), req.applyStart(), req.applyEnd());
		List<String> names = courseNames(req.courses());
		if (roundRepository.existsByYear(req.year())) {
			throw duplicateYear();
		}

		Round round = Round.create(req.year(), ROUND_NO, req.startDate(), req.endDate(), req.applyStart(),
				req.applyEnd());
		round.updateAwardText(AwardText.normalize(req.awardText()));
		try {
			roundRepository.saveAndFlush(round);
		} catch (DataIntegrityViolationException e) {
			// 같은 연도를 동시에 만든 경우 (UNIQUE(year, round_no))
			throw duplicateYear();
		}

		for (int i = 0; i < req.courses().size(); i++) {
			CourseCreateRequest c = req.courses().get(i);
			courseRepository.save(Course.create(round, names.get(i), Boolean.TRUE.equals(c.family()),
					c.targetPages(), c.targetBooks(), c.targetReviews(), i + 1));
		}
		courseRepository.flush();

		log.info("새 회차 저장 adminId={} roundId={} year={} courses={}", adminId, round.getId(), req.year(),
				names.size());
		return toDetail(round);
	}

	// 기간·시상 안내 수정. 시상 안내를 비우면 지움
	@Transactional
	public AdminRoundDetail update(Long adminId, Long roundId, RoundUpdateRequest req) {
		Round round = lockOpenRound(roundId);
		validateDates(req.startDate(), req.endDate(), req.applyStart(), req.applyEnd());

		String before = period(round);
		round.updatePeriod(req.startDate(), req.endDate(), req.applyStart(), req.applyEnd());
		String awardText = AwardText.normalize(req.awardText());
		boolean awardChanged = !Objects.equals(round.getAwardText(), awardText);
		round.updateAwardText(awardText);
		roundRepository.flush();
		log.info("회차 수정 adminId={} roundId={} {} -> {} awardTextChanged={}", adminId, roundId, before, period(round),
				awardChanged);
		return toDetail(round);
	}

	// 코스 추가. 맨 뒤 순서
	@Transactional
	public AdminCourseItem addCourse(Long adminId, Long roundId, CourseCreateRequest req) {
		Round round = lockOpenRound(roundId);
		if (courseRepository.countByRoundId(roundId) >= MAX_COURSES) {
			throw ApiException.conflict("TOO_MANY_COURSES", "코스는 " + MAX_COURSES + "개까지 만들 수 있습니다.");
		}
		String name = req.name().strip();
		if (courseRepository.existsByRoundIdAndName(roundId, name)) {
			throw duplicateCourseName(name);
		}

		Course course = Course.create(round, name, Boolean.TRUE.equals(req.family()), req.targetPages(),
				req.targetBooks(), req.targetReviews(), courseRepository.maxSortOrder(roundId) + 1);
		courseRepository.saveAndFlush(course);
		log.info("코스 추가 adminId={} roundId={} courseId={} targets={}", adminId, roundId, course.getId(),
				course.targetsText());
		return AdminCourseItem.from(course, 0);
	}

	// 코스 수정. 신청자가 있어도 이름·기준·순서는 수정, 가족 여부는 변경 불가
	@Transactional
	public AdminCourseItem updateCourse(Long adminId, Long courseId, CourseUpdateRequest req) {
		Course course = findCourse(courseId);
		Long roundId = course.getRound().getId();
		lockOpenRound(roundId);

		String name = req.name().strip();
		if (courseRepository.existsByRoundIdAndNameAndIdNot(roundId, name, courseId)) {
			throw duplicateCourseName(name);
		}
		long enrollments = courseRepository.countEnrollments(courseId);
		if (enrollments > 0 && course.isFamily() != req.family()) {
			throw ApiException.conflict("COURSE_FAMILY_LOCKED", "신청자가 있는 코스는 가족 코스 여부를 바꿀 수 없습니다.");
		}

		String before = course.targetsText();
		course.update(name, req.family(), req.targetPages(), req.targetBooks(), req.targetReviews(),
				req.sortOrder());
		courseRepository.flush();
		log.info("코스 수정 adminId={} courseId={} targets {} -> {} enrollments={}", adminId, courseId, before,
				course.targetsText(), enrollments);
		return AdminCourseItem.from(course, enrollments);
	}

	// 코스 삭제. 신청자·코스 변경 이력이 없고, 마지막 코스가 아닐 때만
	@Transactional
	public void deleteCourse(Long adminId, Long courseId) {
		Course course = findCourse(courseId);
		Long roundId = course.getRound().getId();
		lockOpenRound(roundId);

		if (courseRepository.countEnrollments(courseId) > 0 || courseRepository.countCourseChanges(courseId) > 0) {
			throw courseInUse();
		}
		if (courseRepository.countByRoundId(roundId) <= 1) {
			throw ApiException.conflict("LAST_COURSE", "회차에는 코스가 1개 이상 있어야 합니다.");
		}
		try {
			courseRepository.delete(course);
			courseRepository.flush();
		} catch (DataIntegrityViolationException e) {
			// 확인과 삭제 사이에 누가 이 코스로 신청한 경우 (외래 키)
			throw courseInUse();
		}
		log.info("코스 삭제 adminId={} roundId={} courseId={}", adminId, roundId, courseId);
	}

	// ------------------------------------------------------------

	// 회차를 잠그고, 끝난 회차면 409
	private Round lockOpenRound(Long roundId) {
		Round round = roundRepository.findByIdForUpdate(roundId).orElseThrow(AdminRoundService::roundNotFound);
		if (round.isEnded(LocalDate.now(clock))) {
			throw ApiException.conflict("ROUND_ENDED", "운영이 끝난 회차는 수정할 수 없습니다.");
		}
		return round;
	}

	private Course findCourse(Long courseId) {
		return courseRepository.findById(courseId)
				.orElseThrow(() -> ApiException.notFound("COURSE_NOT_FOUND", "코스를 찾을 수 없습니다."));
	}

	private AdminRoundDetail toDetail(Round r) {
		LocalDate today = LocalDate.now(clock);
		Map<Long, Long> counts = courseRepository.countEnrollmentsByRound(r.getId()).stream()
				.collect(Collectors.toMap(CourseRepository.EnrollmentCount::getCourseId,
						CourseRepository.EnrollmentCount::getCount));
		List<AdminCourseItem> courses = courseRepository.findByRoundIdOrderBySortOrderAscIdAsc(r.getId()).stream()
				.map(c -> AdminCourseItem.from(c, counts.getOrDefault(c.getId(), 0L)))
				.toList();
		return new AdminRoundDetail(r.getId(), r.getYear(), r.getRoundNo(), r.getStartDate(), r.getEndDate(),
				r.getApplyStart(), r.getApplyEnd(), r.isApplyOpen(today), r.isEnded(today), r.getAwardText(), courses);
	}

	private static void validateDates(LocalDate start, LocalDate end, LocalDate applyStart, LocalDate applyEnd) {
		if (start.isAfter(end)) {
			throw invalidDates("운영 시작일이 운영 종료일보다 늦습니다.");
		}
		if (applyStart.isAfter(applyEnd)) {
			throw invalidDates("신청 시작일이 신청 마감일보다 늦습니다.");
		}
		if (applyEnd.isAfter(end)) {
			throw invalidDates("신청 마감일은 운영 종료일보다 늦을 수 없습니다.");
		}
	}

	// 앞뒤 공백을 지운 이름. 같은 이름이 두 번 있으면 400
	private static List<String> courseNames(List<CourseCreateRequest> courses) {
		List<String> names = courses.stream().map(c -> c.name().strip()).toList();
		Set<String> seen = new HashSet<>();
		for (String name : names) {
			if (!seen.add(name)) {
				throw duplicateCourseName(name);
			}
		}
		return names;
	}

	private static String period(Round r) {
		return r.getStartDate() + "~" + r.getEndDate() + " apply " + r.getApplyStart() + "~" + r.getApplyEnd();
	}

	private static ApiException roundNotFound() {
		return ApiException.notFound("ROUND_NOT_FOUND", "회차를 찾을 수 없습니다.");
	}

	private static ApiException invalidDates(String message) {
		return ApiException.badRequest("INVALID_DATES", message);
	}

	private static ApiException duplicateYear() {
		return ApiException.conflict("ROUND_DUPLICATE", "이미 같은 연도의 회차가 있습니다.");
	}

	private static ApiException duplicateCourseName(String name) {
		return ApiException.badRequest("DUPLICATE_COURSE_NAME", "같은 이름의 코스가 있습니다: " + name);
	}

	private static ApiException courseInUse() {
		return ApiException.conflict("COURSE_IN_USE", "참가 신청이나 코스 변경 기록이 있는 코스는 삭제할 수 없습니다.");
	}
}
