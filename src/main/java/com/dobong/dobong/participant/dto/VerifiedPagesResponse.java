package com.dobong.dobong.participant.dto;

import com.dobong.dobong.progress.CompletionStatus;

/**
 * 확인한 누적 쪽수 저장·수정 결과
 *
 * @param status 저장한 값으로 다시 판정한 완주 상태
 * @param pages  누적 쪽수 자세히
 */
public record VerifiedPagesResponse(long enrollmentId, CompletionStatus status, PagesInfo pages) {
}
