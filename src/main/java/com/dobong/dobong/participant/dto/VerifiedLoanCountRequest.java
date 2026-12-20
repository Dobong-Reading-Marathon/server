package com.dobong.dobong.participant.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/**
 * 확인한 대출 권수 저장·수정 요청 (F-0803)
 *
 * @param verifiedLoanCount 관리자가 도서관 시스템에서 확인한 대출 권수. null이면 저장한 값을 지운다
 */
public record VerifiedLoanCountRequest(
		@Min(value = 0, message = "대출 권수는 0 이상이어야 합니다.")
		@Max(value = 10000, message = "대출 권수가 너무 큽니다.")
		Integer verifiedLoanCount) {
}
