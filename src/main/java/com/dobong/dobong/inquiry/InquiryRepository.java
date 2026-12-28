package com.dobong.dobong.inquiry;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * 질문 조회·저장
 */

public interface InquiryRepository extends JpaRepository<Inquiry, Long> {
    
}
