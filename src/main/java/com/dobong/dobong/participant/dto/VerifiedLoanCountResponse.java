package com.dobong.dobong.participant.dto;

import com.dobong.dobong.progress.CompletionStatus;

/**
 * 확인한 대출 권수 저장·수정 결과 (F-0803)
 *
 * @param status 저장한 값으로 다시 판정한 완주 상태
 * @param loan   대출 권수 자세히
 */
public record VerifiedLoanCountResponse(long enrollmentId, CompletionStatus status, LoanInfo loan) {
}
