package com.dobong.dobong.inquiry.dto;

import com.dobong.dobong.inquiry.Inquiry;
import com.dobong.dobong.inquiry.InquiryCategory;
import java.time.Instant;

/**
 * 관리자가 보는 질문 한 건
 *
 * @param id         질문 id. 답변을 달 때 사용
 * @param userName   질문한 참가자 이름
 * @param category   질문 파트
 * @param question   질문 내용
 * @param createdAt  질문을 남긴 시각
 * @param answered   답변이 달렸으면 true
 * @param answer     답변 내용. 답변 전에는 null
 * @param answeredAt 답변을 남긴 시각. 답변 전에는 null
 */
public record AdminInquiryResponse(
        Long id,
        String userName,
        InquiryCategory category,
        String question,
        Instant createdAt,
        boolean answered,
        String answer,
        Instant answeredAt
) {
    // 질문과 참가자 이름을 응답 모양으로 바꾸기
    public static AdminInquiryResponse of(Inquiry inquiry, String userName) {
        return new AdminInquiryResponse(
                inquiry.getId(),
                userName,
                inquiry.getCategory(),
                inquiry.getQuestion(),
                inquiry.getCreatedAt(),
                inquiry.getAnsweredAt() != null,
                inquiry.getAnswer(),
                inquiry.getAnsweredAt()
        );
    }
}