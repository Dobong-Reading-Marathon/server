package com.dobong.dobong.inquiry;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 참가자가 남긴 질문 한 건 (inquiries, V27)
 * 답변 관련 값은 관리자가 답변하기 전까지 null이다.
 */
@Entity
@Table(name = "inquiries")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Inquiry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 질문한 참가자
    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;

    // 질문 파트. DB에는 글자로 저장
    @Enumerated(EnumType.STRING)
    @Column(name = "category", nullable = false, updatable = false)
    private InquiryCategory category;

    // 질문 내용
    @Column(name = "question", nullable = false, updatable = false)
    private String question;

    // 질문을 남긴 시각
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    // 답변 내용
    @Column(name = "answer")
    private String answer;

    // 답변을 남긴 시각
    @Column(name = "answered_at")
    private Instant answeredAt;

    // 답변을 남긴 관리자 (admins.id)
    @Column(name = "answered_by")
    private Long answeredBy;

    // 질문을 만들 때 쓰는 메서드. id는 DB가 정한다
    public static Inquiry of(Long userId, InquiryCategory category, String question) {
        Inquiry inquiry = new Inquiry();
        inquiry.userId = userId;
        inquiry.category = category;
        inquiry.question = question;
        inquiry.createdAt = Instant.now();
        return inquiry;
    }

    // 관리자가 답변을 달 때 쓰는 메서드 . 다시 부르면 새 답변으로 바뀐다.
    public void answer(String answer, Long adminId){
        this.answer = answer;
        this.answeredAt = Instant.now();
        this.answeredBy = adminId;
    }
}