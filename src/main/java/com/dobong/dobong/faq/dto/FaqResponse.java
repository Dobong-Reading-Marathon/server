package com.dobong.dobong.faq.dto;

import com.dobong.dobong.faq.Faq;
import com.dobong.dobong.inquiry.InquiryCategory;

// 참가자가 보는 자주 묻는 질문 한 건
public record FaqResponse(

        // faq id
        Long id,

        // 질문 파트
        InquiryCategory category,

        // 많이 한 질문
        String question,

        // 질문에 대한 답변
        String answer
) {

    // 엔티티를 응답 모양으로 바꾸기
    public static FaqResponse of(Faq faq) {
        return new FaqResponse(
                faq.getId(),
                faq.getCategory(),
                faq.getQuestion(),
                faq.getAnswer()
        );
    }
}