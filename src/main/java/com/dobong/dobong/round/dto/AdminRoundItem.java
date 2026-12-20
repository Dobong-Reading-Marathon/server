package com.dobong.dobong.round.dto;

import com.dobong.dobong.round.Round;
import java.time.LocalDate;

/**
 * 관리자 회차 선택 목록의 한 줄 (F-0806)
 *
 * @param current 참가자 앱의 현재 회차(/api/rounds/current)와 같은 회차. 화면의 "진행 중" 표시와 처음 선택값
 */
public record AdminRoundItem(Long id, int year, int roundNo, LocalDate startDate, LocalDate endDate,
		LocalDate applyStart, LocalDate applyEnd, boolean current) {

	public static AdminRoundItem from(Round r, boolean current) {
		return new AdminRoundItem(r.getId(), r.getYear(), r.getRoundNo(), r.getStartDate(), r.getEndDate(),
				r.getApplyStart(), r.getApplyEnd(), current);
	}
}
