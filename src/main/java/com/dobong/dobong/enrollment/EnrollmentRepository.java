package com.dobong.dobong.enrollment;

import java.util.List;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EnrollmentRepository extends JpaRepository<Enrollment, Long> {

	Optional<Enrollment> findByUserIdAndRoundId(Long userId, Long roundId);

	boolean existsByUserIdAndRoundId(Long userId, Long roundId);

	// 요청으로 받은 참가 id가 본인 것인지 확인 (IDOR 방지). 책 등록, 독서기록 등에서 사용
	boolean existsByIdAndUserId(Long id, Long userId);

	// 내 참가를 행 잠금으로 조회 (코스 변경 F-0202). 남의 참가면 빈 값
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("SELECT e FROM Enrollment e WHERE e.id = :id AND e.userId = :userId")
	Optional<Enrollment> findMineForUpdate(@Param("id") Long id, @Param("userId") Long userId);

	// 내 모든 신청 (내서재 F-0503)
	List<Enrollment> findByUserId(Long userId);
}
