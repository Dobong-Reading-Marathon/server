package com.dobong.dobong.admin.round;

import com.dobong.dobong.round.Round;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * 회차·코스를 참가 신청이 쓰고 있는지 확인 (F-0806)
 *
 * 신청이 있는 회차·코스는 지우지 않음 (enrollments, enrollment_course_changes가 참조)
 */
public interface AdminRoundUsageRepository extends Repository<Round, Long> {

	interface IdCount {
		Long getId();

		long getCount();
	}

	// 회차별 참가 신청 수 (목록 화면)
	@Query(value = "SELECT round_id AS id, count(*) AS count FROM enrollments GROUP BY round_id", nativeQuery = true)
	List<IdCount> countEnrollmentsByRound();

	// 한 회차의 코스별 참가 신청 수 (상세 화면)
	@Query(value = "SELECT course_id AS id, count(*) AS count FROM enrollments WHERE round_id = :roundId GROUP BY course_id",
			nativeQuery = true)
	List<IdCount> countEnrollmentsByCourse(@Param("roundId") Long roundId);

	@Query(value = "SELECT EXISTS (SELECT 1 FROM enrollments WHERE round_id = :roundId)", nativeQuery = true)
	boolean roundInUse(@Param("roundId") Long roundId);

	// 지금 이 코스로 신청했거나, 코스 변경 이력에 남아 있는 코스
	@Query(value = """
			SELECT EXISTS (SELECT 1 FROM enrollments WHERE course_id = :courseId)
			    OR EXISTS (SELECT 1 FROM enrollment_course_changes
			               WHERE from_course_id = :courseId OR to_course_id = :courseId)""", nativeQuery = true)
	boolean courseInUse(@Param("courseId") Long courseId);
}
