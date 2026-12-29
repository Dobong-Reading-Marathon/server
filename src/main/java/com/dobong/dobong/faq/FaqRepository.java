package com.dobong.dobong.faq;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * 자주 묻는 질문 조회·저장
 */

public interface FaqRepository extends JpaRepository<Faq, Long> {
    
}