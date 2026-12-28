package com.dobong.dobong.inquiry.dto;

import com.dobong.dobong.inquiry.Inquiry;
import com.dobong.dobong.inquiry.InquiryCategory;
import java.time.Instant;

/**
 * 내가 한 질문 한 건
 *
 * @param id         질문 id. 서버와 주고받을 때 사용
 * @param myNo       내가 한 질문 번호. 가장 먼저 한 질문이 1번
 * @param category   질문 파트
 * @param question   질문 내용
 * @param createdAt  질문을 남긴 시각
 * @param answered   답변이 달렸으면 true
 * @param answer     답변 내용. 답변 전에는 null
 * @param answeredAt 답변을 남긴 시각. 답변 전에는 null
 */
public record MyInquiryResponse(
        Long id,
        int myNo,
        InquiryCategory category,
        String question,
        Instant createdAt,
        boolean answered,
        String answer,
        Instant answeredAt
) {
    // 엔티티를 응답 모양으로 바꾸기
    public static MyInquiryResponse of(Inquiry inquiry, int myNo) {
        return new MyInquiryResponse(
                inquiry.getId(),
                myNo,
                inquiry.getCategory(),
                inquiry.getQuestion(),
                inquiry.getCreatedAt(),
                inquiry.getAnsweredAt() != null,
                inquiry.getAnswer(),
                inquiry.getAnsweredAt()
        );
    }
}