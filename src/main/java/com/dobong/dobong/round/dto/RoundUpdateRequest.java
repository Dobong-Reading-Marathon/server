package com.dobong.dobong.round.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/**
 * 회차 정보 수정 요청 (F-0806 기간, F-0204 시상 안내). 연도는 바꾸지 않음. 날짜 사이 규칙은 서비스에서 검사
 *
 * @param awardText 시상 안내 글. 비우거나 보내지 않으면 지움. 줄바꿈 가능, 1,000자까지
 */
public record RoundUpdateRequest(
		@NotNull(message = "운영 시작일을 입력해 주세요.")
		LocalDate startDate,

		@NotNull(message = "운영 종료일을 입력해 주세요.")
		LocalDate endDate,

		@NotNull(message = "신청 시작일을 입력해 주세요.")
		LocalDate applyStart,

		@NotNull(message = "신청 마감일을 입력해 주세요.")
		LocalDate applyEnd,

		@Size(max = 1000, message = "시상 안내는 1,000자 이하로 입력해 주세요.")
		@Pattern(regexp = AwardText.ALLOWED, message = "시상 안내에 사용할 수 없는 문자가 있습니다.")
		String awardText
) {
}
