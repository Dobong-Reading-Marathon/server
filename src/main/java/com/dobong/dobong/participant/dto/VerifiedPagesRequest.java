package com.dobong.dobong.participant.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/**
 * 확인한 누적 쪽수 저장·수정 요청
 *
 * @param verifiedPages 관리자가 확인한 누적 쪽수. null이면 저장한 값을 지운다
 */
public record VerifiedPagesRequest(
		@Min(value = 0, message = "쪽수는 0 이상이어야 합니다.")
		@Max(value = 1000000, message = "쪽수가 너무 큽니다.")
		Integer verifiedPages) {
}
