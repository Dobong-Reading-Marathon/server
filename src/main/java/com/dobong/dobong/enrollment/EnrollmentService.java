package com.dobong.dobong.enrollment;

import com.dobong.dobong.common.ApiException;
import com.dobong.dobong.enrollment.dto.EnrollmentResponse;
import com.dobong.dobong.round.Course;
import com.dobong.dobong.round.CourseRepository;
import com.dobong.dobong.round.Round;
import com.dobong.dobong.round.RoundService;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * [F-0205] 회차 참가 신청, [F-0202] 코스 변경
 *
 * userId는 항상 로그인 토큰에서 받은 값만 사용 (컨트롤러의 principal.userId()).
 * "오늘"은 한국 날짜 (TimeConfig의 Clock).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EnrollmentService {

	private final EnrollmentRepository enrollmentRepository;
	private final EnrollmentCourseChangeRepository courseChangeRepository;
	private final CourseRepository courseRepository;
	private final RoundService roundService;
	private final Clock clock;

	@Transactional
	public EnrollmentResponse enroll(Long userId, Long courseId) {
		Course course = courseRepository.findById(courseId)
				.orElseThrow(() -> ApiException.notFound("COURSE_NOT_FOUND", "코스를 찾을 수 없습니다."));
		Round round = course.getRound();

		if (!round.isApplyOpen(LocalDate.now(clock))) {
			throw ApiException.badRequest("APPLY_CLOSED", "참가 신청 기간이 아닙니다.");
		}
		if (enrollmentRepository.existsByUserIdAndRoundId(userId, round.getId())) {
			throw alreadyEnrolled();
		}

		Enrollment saved;
		try {
			// 바로 INSERT해서 동시에 두 번 누른 경우도 여기서 잡음 (DB UNIQUE)
			saved = enrollmentRepository.saveAndFlush(Enrollment.create(userId, course, clock.instant()));
		} catch (DataIntegrityViolationException e) {
			throw alreadyEnrolled();
		}

		// 개인정보 없이 id만 기록
		log.info("참가 신청 userId={} roundId={} courseId={}", userId, round.getId(), course.getId());
		return EnrollmentResponse.from(saved);
	}

	// 현재 회차(F-0201 규칙)의 내 참가. 신청 안 했으면 빈 값
	@Transactional(readOnly = true)
	public Optional<EnrollmentResponse> current(Long userId) {
		Round round = roundService.findCurrentRound()
				.orElseThrow(() -> ApiException.notFound("ROUND_NOT_FOUND", "진행 중인 회차가 없습니다."));
		return enrollmentRepository.findByUserIdAndRoundId(userId, round.getId())
				.map(EnrollmentResponse::from);
	}

	/**
	 * [F-0202] 코스 변경
	 *
	 * - 신청 기간에만, 같은 회차의 코스로만. 횟수 제한 없음
	 * - 완주가 확정된 참가는 변경 불가
	 * - 지금과 같은 코스면 아무것도 바꾸지 않음 (두 번 눌러도 안전)
	 * - 행을 잠가 동시에 두 번 바꿔도 이력이 꼬이지 않게 함
	 */
	@Transactional
	public EnrollmentResponse changeCourse(Long userId, Long enrollmentId, Long courseId) {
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
		if (fromCourseId.equals(course.getId())) {
			return EnrollmentResponse.from(enrollment);
		}

		enrollment.changeCourse(course);
		enrollmentRepository.saveAndFlush(enrollment);
		courseChangeRepository.save(EnrollmentCourseChange.of(enrollment.getId(), fromCourseId, course.getId(),
				clock.instant()));

		log.info("코스 변경 userId={} enrollmentId={} fromCourseId={} toCourseId={}", userId, enrollment.getId(),
				fromCourseId, course.getId());
		return EnrollmentResponse.from(enrollment);
	}

	private static ApiException alreadyEnrolled() {
		return ApiException.conflict("ALREADY_ENROLLED", "이미 이 회차에 참가 신청했습니다.");
	}
}
