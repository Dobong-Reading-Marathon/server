package com.dobong.dobong.round.dto;

import java.time.LocalDate;
import java.util.List;

/**
 * 관리자 회차 상세 (F-0806)
 *
 * @param applyOpen 오늘(한국 날짜) 참가 신청을 받는지
 * @param ended     운영 종료일이 지났는지. true면 기간·코스·시상 안내 수정 불가
 * @param awardText 시상 안내 글 (F-0204). 없으면 null
 * @param courses   순서대로
 */
public record AdminRoundDetail(Long id, int year, int roundNo, LocalDate startDate, LocalDate endDate,
		LocalDate applyStart, LocalDate applyEnd, boolean applyOpen, boolean ended, String awardText,
		List<AdminCourseItem> courses) {
}
