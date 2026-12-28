package com.dobong.dobong.inquiry.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * 답변 달기 요청 (관리자)
 *
 * @param answer 답변 내용. 빈칸만 있으면 안 됨
 */
public record InquiryAnswerRequest(
        @NotBlank(message = "답변 내용을 입력해 주세요.")
        String answer
) {
}