package com.dobong.dobong.faq;

import com.dobong.dobong.inquiry.InquiryCategory;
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
 * 관리자가 등록한 자주 묻는 질문 한 건 (faqs, V27)
 */

@Entity
@Table(name="faqs")
@Getter
@NoArgsConstructor(access=AccessLevel.PROTECTED)
public class Faq{

    @Id
    @GeneratedValue(strategy=GenerationType.IDENTITY)
    private Long id;

    //질문 파트 (직접 질의응답과 같은 값을 쓴다)
    @Enumerated(EnumType.STRING)
    @Column(name="category",nullable=false)
    private InquiryCategory category;

    // 많이 한 질문
    @Column(name="question",nullable=false)
    private String question;

    // 질문에 대한 답변
    @Column(name="answer",nullable = false)
    private String answer;

    // 등록한 시각
    @Column(name="created_at",nullable = false,updatable = false)
    private Instant createdAt;

    // 가장 마지막으로 수정한 시각 (처음=등록한 시각)
    @Column(name="updated_at",nullable = false)
    private Instant updatedAt;

    // FAQ를 만들 때 쓰는 메서드. id는 DB가 정한다
    public static Faq of(InquiryCategory category, String question, String answer) {
        Instant now = Instant.now();
        Faq faq = new Faq();
        faq.category = category;
        faq.question = question;
        faq.answer = answer;
        faq.createdAt = now;
        faq.updatedAt = now;
        return faq;
    }

    // FAQ를 수정할 때 쓰는 메서드
    public void update(InquiryCategory category, String question, String answer) {
        this.category = category;
        this.question = question;
        this.answer = answer;
        this.updatedAt = Instant.now();
    }
}