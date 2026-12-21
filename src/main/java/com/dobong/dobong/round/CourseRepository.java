package com.dobong.dobong.round;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CourseRepository extends JpaRepository<Course, Long> {

	List<Course> findByRoundIdOrderBySortOrderAscIdAsc(Long roundId);

	// 아래는 관리자 코스 수정 (F-0806)

	long countByRoundId(Long roundId);

	boolean existsByRoundIdAndName(Long roundId, String name);

	boolean existsByRoundIdAndNameAndIdNot(Long roundId, String name, Long id);

	@Query("SELECT COALESCE(MAX(c.sortOrder), 0) FROM Course c WHERE c.round.id = :roundId")
	int maxSortOrder(@Param("roundId") Long roundId);

	// 코스별 참가 신청 수 (회차 상세에 표시)
	interface EnrollmentCount {
		Long getCourseId();
		Long getCount();
	}

	@Query(value = """
			SELECT course_id AS "courseId", COUNT(*) AS "count"
			FROM enrollments
			WHERE round_id = :roundId
			GROUP BY course_id
			""", nativeQuery = true)
	List<EnrollmentCount> countEnrollmentsByRound(@Param("roundId") Long roundId);

	@Query(value = "SELECT COUNT(*) FROM enrollments WHERE course_id = :courseId", nativeQuery = true)
	long countEnrollments(@Param("courseId") Long courseId);

	// 코스 변경 이력(F-0202)에서 이 코스를 쓰는 수. 0이 아니면 삭제 불가 (외래 키)
	@Query(value = """
			SELECT COUNT(*) FROM enrollment_course_changes
			WHERE from_course_id = :courseId OR to_course_id = :courseId
			""", nativeQuery = true)
	long countCourseChanges(@Param("courseId") Long courseId);
}
