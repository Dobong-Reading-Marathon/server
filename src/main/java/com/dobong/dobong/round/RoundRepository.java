package com.dobong.dobong.round;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RoundRepository extends JpaRepository<Round, Long> {

	// 관리자 회차 선택 목록 (최근 회차 먼저, F-0806)
	List<Round> findAllByOrderByYearDescRoundNoDesc();

	boolean existsByYear(int year);
}
