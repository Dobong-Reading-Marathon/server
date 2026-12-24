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

	// 가족 대표의 참가를 행 잠금으로 조회 (F-0203). 구성원 연결과 대표의 코스 변경이 동시에 일어나도 인원·역할이 꼬이지 않게
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("SELECT e FROM Enrollment e WHERE e.userId = :userId AND e.round.id = :roundId")
	Optional<Enrollment> findByUserIdAndRoundIdForUpdate(@Param("userId") Long userId, @Param("roundId") Long roundId);

	// 관리자가 고른 가족 대표의 참가를 행 잠금으로 조회 (F-0805)
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("SELECT e FROM Enrollment e WHERE e.id = :id")
	Optional<Enrollment> findByIdForUpdate(@Param("id") Long id);

	// 대표에 연결된 구성원 수 (F-0203)
	long countByFamilyLeaderEnrollmentId(Long leaderEnrollmentId);

	// 내 모든 신청 (내서재 F-0503)
	List<Enrollment> findByUserId(Long userId);
}
