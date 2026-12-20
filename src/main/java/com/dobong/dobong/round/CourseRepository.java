package com.dobong.dobong.round;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CourseRepository extends JpaRepository<Course, Long> {

	List<Course> findByRoundIdOrderBySortOrderAscIdAsc(Long roundId);

	// 같은 회차의 코스 이름 중복 확인 (F-0806). V17 UNIQUE (round_id, name)과 같은 규칙
	boolean existsByRoundIdAndName(Long roundId, String name);

	boolean existsByRoundIdAndNameAndIdNot(Long roundId, String name, Long id);

	// 새 코스를 맨 뒤에 놓을 때 쓰는 순서 값. 코스가 없으면 0
	@Query("SELECT COALESCE(MAX(c.sortOrder), 0) FROM Course c WHERE c.round.id = :roundId")
	int findMaxSortOrder(@Param("roundId") Long roundId);
}
