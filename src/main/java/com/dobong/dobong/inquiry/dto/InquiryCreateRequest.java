package com.dobong.dobong.inquiry.dto;

import com.dobong.dobong.inquiry.InquiryCategory;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * 질문 남기기 요청.
 * 작성자는 받지 않고 로그인 정보에서 가져온다.
 */
public record InquiryCreateRequest(
        // 질문 파트
        @NotNull(message = "질문 파트를 선택해 주세요.")
        InquiryCategory category,

        // 질문 내용. 빈칸만 있으면 안 됨
        @NotBlank(message = "질문 내용을 입력해 주세요.")
        String question
) {
}