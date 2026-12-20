package com.dobong.dobong.round;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RoundRepository extends JpaRepository<Round, Long> {

	// 관리자 회차 목록 (F-0806). 최근 회차가 먼저
	List<Round> findAllByOrderByYearDescRoundNoDesc();

	// 같은 연도·회차 번호 중복 확인. V1 UNIQUE (year, round_no)와 같은 규칙
	boolean existsByYearAndRoundNo(int year, int roundNo);

	boolean existsByYearAndRoundNoAndIdNot(int year, int roundNo, Long id);
}
