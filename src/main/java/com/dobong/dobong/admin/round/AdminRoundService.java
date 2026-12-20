package com.dobong.dobong.admin.round;

import com.dobong.dobong.admin.round.AdminRoundDtos.CourseItem;
import com.dobong.dobong.admin.round.AdminRoundDtos.CourseRequest;
import com.dobong.dobong.admin.round.AdminRoundDtos.RoundDetail;
import com.dobong.dobong.admin.round.AdminRoundDtos.RoundRequest;
import com.dobong.dobong.admin.round.AdminRoundDtos.RoundSummary;
import com.dobong.dobong.admin.round.AdminRoundUsageRepository.IdCount;
import com.dobong.dobong.common.ApiException;
import com.dobong.dobong.round.Course;
import com.dobong.dobong.round.CourseRepository;
import com.dobong.dobong.round.Round;
import com.dobong.dobong.round.RoundRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * [F-0806] 관리자 회차·코스 관리
 *
 * - 회차: 목록, 상세(코스 포함), 추가, 수정, 삭제
 * - 코스: 추가, 수정(이름, 가족 코스 여부, 완주 기준, 순서), 삭제
 * - 같은 연도·회차 번호, 같은 회차 안의 같은 코스 이름은 409
 * - 참가 신청이 있는 회차·코스는 지우지 않음 (409). 코스 변경 이력이 있는 코스도 지우지 않음
 * - 신청이 있어도 기간과 완주 기준은 바꿀 수 있음. 집계는 조회할 때 계산하므로 바뀐 기준이 바로 반영됨
 * - 모든 관리자(STAFF 포함)가 사용. 로그에는 id만 남김
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AdminRoundService {

	private final RoundRepository roundRepository;
	private final CourseRepository courseRepository;
	private final AdminRoundUsageRepository usageRepository;
	private final Clock clock;

	@Transactional(readOnly = true)
	public List<RoundSummary> list() {
		Map<Long, Long> counts = toMap(usageRepository.countEnrollmentsByRound());
		return roundRepository.findAllByOrderByYearDescRoundNoDesc().stream()
				.map(r -> RoundSummary.of(r, counts.getOrDefault(r.getId(), 0L)))
				.toList();
	}

	@Transactional(readOnly = true)
	public RoundDetail detail(Long roundId) {
		return toDetail(findRound(roundId));
	}

	@Transactional
	public RoundDetail createRound(Long adminId, RoundRequest request) {
		validatePeriod(request);
		if (roundRepository.existsByYearAndRoundNo(request.year(), request.roundNo())) {
			throw duplicateRound();
		}
		Round round = Round.create(request.year(), request.roundNo(), request.startDate(), request.endDate(),
				request.applyStart(), request.applyEnd());
		saveRound(round);
		log.info("회차 추가 adminId={} roundId={}", adminId, round.getId());
		return toDetail(round);
	}

	@Transactional
	public RoundDetail updateRound(Long adminId, Long roundId, RoundRequest request) {
		Round round = findRound(roundId);
		validatePeriod(request);
		if (roundRepository.existsByYearAndRoundNoAndIdNot(request.year(), request.roundNo(), roundId)) {
			throw duplicateRound();
		}
		round.update(request.year(), request.roundNo(), request.startDate(), request.endDate(),
				request.applyStart(), request.applyEnd());
		saveRound(round);
		log.info("회차 수정 adminId={} roundId={}", adminId, roundId);
		return toDetail(round);
	}

	// 신청이 없는 회차만. 그 회차의 코스도 함께 지움
	@Transactional
	public void deleteRound(Long adminId, Long roundId) {
		Round round = findRound(roundId);
		if (usageRepository.roundInUse(roundId)) {
			throw ApiException.conflict("ROUND_IN_USE", "참가 신청이 있는 회차는 삭제할 수 없습니다.");
		}
		courseRepository.deleteAll(courseRepository.findByRoundIdOrderBySortOrderAscIdAsc(roundId));
		roundRepository.delete(round);
		roundRepository.flush();
		log.info("회차 삭제 adminId={} roundId={}", adminId, roundId);
	}

	@Transactional
	public CourseItem createCourse(Long adminId, Long roundId, CourseRequest request) {
		Round round = findRound(roundId);
		String name = normalizeName(request.name());
		if (courseRepository.existsByRoundIdAndName(roundId, name)) {
			throw duplicateCourseName();
		}
		int sortOrder = request.sortOrder() != null
				? request.sortOrder()
				: courseRepository.findMaxSortOrder(roundId) + 1;
		Course course = Course.create(round, name, Boolean.TRUE.equals(request.family()), request.targetPages(),
				request.targetBooks(), request.targetReviews(), sortOrder);
		saveCourse(course);
		log.info("코스 추가 adminId={} roundId={} courseId={}", adminId, roundId, course.getId());
		return CourseItem.of(course, roundId, 0);
	}

	@Transactional
	public CourseItem updateCourse(Long adminId, Long courseId, CourseRequest request) {
		Course course = findCourse(courseId);
		Long roundId = course.getRound().getId();
		String name = normalizeName(request.name());
		if (courseRepository.existsByRoundIdAndNameAndIdNot(roundId, name, courseId)) {
			throw duplicateCourseName();
		}
		int sortOrder = request.sortOrder() != null ? request.sortOrder() : course.getSortOrder();
		course.update(name, Boolean.TRUE.equals(request.family()), request.targetPages(), request.targetBooks(),
				request.targetReviews(), sortOrder);
		saveCourse(course);
		log.info("코스 수정 adminId={} courseId={}", adminId, courseId);
		long enrollmentCount = toMap(usageRepository.countEnrollmentsByCourse(roundId)).getOrDefault(courseId, 0L);
		return CourseItem.of(course, roundId, enrollmentCount);
	}

	@Transactional
	public void deleteCourse(Long adminId, Long courseId) {
		Course course = findCourse(courseId);
		if (usageRepository.courseInUse(courseId)) {
			throw ApiException.conflict("COURSE_IN_USE", "참가 신청이나 코스 변경 기록이 있는 코스는 삭제할 수 없습니다.");
		}
		courseRepository.delete(course);
		courseRepository.flush();
		log.info("코스 삭제 adminId={} courseId={}", adminId, courseId);
	}

	// 운영 기간, 참가 신청 기간의 앞뒤. V17 CHECK와 같은 규칙
	static void validatePeriod(RoundRequest request) {
		if (request.startDate().isAfter(request.endDate())) {
			throw ApiException.badRequest("INVALID_PERIOD", "운영 종료일은 시작일과 같거나 뒤여야 합니다.");
		}
		LocalDate applyStart = request.applyStart();
		LocalDate applyEnd = request.applyEnd();
		if (applyStart != null && applyEnd != null && applyStart.isAfter(applyEnd)) {
			throw ApiException.badRequest("INVALID_APPLY_PERIOD", "참가 신청 마감일은 시작일과 같거나 뒤여야 합니다.");
		}
	}

	private RoundDetail toDetail(Round r) {
		Map<Long, Long> counts = toMap(usageRepository.countEnrollmentsByCourse(r.getId()));
		List<CourseItem> courses = courseRepository.findByRoundIdOrderBySortOrderAscIdAsc(r.getId()).stream()
				.map(c -> CourseItem.of(c, r.getId(), counts.getOrDefault(c.getId(), 0L)))
				.toList();
		long enrollmentCount = counts.values().stream().mapToLong(Long::longValue).sum();
		return new RoundDetail(r.getId(), r.getYear(), r.getRoundNo(), r.getStartDate(), r.getEndDate(),
				r.getApplyStart(), r.getApplyEnd(), r.isApplyOpen(LocalDate.now(clock)), enrollmentCount, courses);
	}

	// 동시에 같은 연도·회차 번호로 저장한 경우 (UNIQUE)
	private void saveRound(Round round) {
		try {
			roundRepository.saveAndFlush(round);
		} catch (DataIntegrityViolationException e) {
			throw duplicateRound();
		}
	}

	// 동시에 같은 이름으로 저장한 경우 (UNIQUE)
	private void saveCourse(Course course) {
		try {
			courseRepository.saveAndFlush(course);
		} catch (DataIntegrityViolationException e) {
			throw duplicateCourseName();
		}
	}

	private Round findRound(Long id) {
		return roundRepository.findById(id)
				.orElseThrow(() -> ApiException.notFound("ROUND_NOT_FOUND", "회차를 찾을 수 없습니다."));
	}

	private Course findCourse(Long id) {
		return courseRepository.findById(id)
				.orElseThrow(() -> ApiException.notFound("COURSE_NOT_FOUND", "코스를 찾을 수 없습니다."));
	}

	private static String normalizeName(String raw) {
		String name = raw.strip();
		if (name.isEmpty()) {
			throw ApiException.badRequest("INVALID_INPUT", "코스 이름을 입력해 주세요.");
		}
		return name;
	}

	private static Map<Long, Long> toMap(List<IdCount> rows) {
		return rows.stream().collect(Collectors.toMap(IdCount::getId, IdCount::getCount));
	}

	private static ApiException duplicateRound() {
		return ApiException.conflict("DUPLICATE_ROUND", "같은 연도에 같은 회차 번호가 이미 있습니다.");
	}

	private static ApiException duplicateCourseName() {
		return ApiException.conflict("DUPLICATE_COURSE_NAME", "이 회차에 같은 이름의 코스가 이미 있습니다.");
	}
}
