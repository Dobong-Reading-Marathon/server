package com.dobong.dobong.round.dto;

import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;

/**
 * 회차 기간 수정 요청 (F-0806). 연도는 바꾸지 않음. 날짜 사이 규칙은 서비스에서 검사
 */
public record RoundPeriodRequest(
		@NotNull(message = "운영 시작일을 입력해 주세요.")
		LocalDate startDate,

		@NotNull(message = "운영 종료일을 입력해 주세요.")
		LocalDate endDate,

		@NotNull(message = "신청 시작일을 입력해 주세요.")
		LocalDate applyStart,

		@NotNull(message = "신청 마감일을 입력해 주세요.")
		LocalDate applyEnd
) {
}
