package com.dobong.dobong.faq.dto;

import com.dobong.dobong.inquiry.InquiryCategory;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

// 자주 묻는 질문 수정 요청 (관리자)
public record FaqUpdateRequest(

        // 수정한 질문 파트
        @NotNull(message = "질문 파트를 선택해 주세요.")
        InquiryCategory category,

        // 수정한 질문 (빈칸 있으면 안됨)
        @NotBlank(message = "질문 내용을 입력해 주세요.")
        String question,

        // 수정한 답변 (빈칸 있으면 안됨)
        @NotBlank(message = "답변 내용을 입력해 주세요.")
        String answer
) {
}
