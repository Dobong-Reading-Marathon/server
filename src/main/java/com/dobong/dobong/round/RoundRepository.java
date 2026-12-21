package com.dobong.dobong.round;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RoundRepository extends JpaRepository<Round, Long> {

	// 관리자 회차 선택 목록 (최근 회차 먼저, F-0806)
	List<Round> findAllByOrderByYearDescRoundNoDesc();

	boolean existsByYear(int year);

	// 회차 기간·코스 수정 때 회차 행을 잠금. 같은 회차의 코스 변경이 동시에 들어와도 차례대로 처리 (F-0806)
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("SELECT r FROM Round r WHERE r.id = :id")
	Optional<Round> findByIdForUpdate(@Param("id") Long id);
}
