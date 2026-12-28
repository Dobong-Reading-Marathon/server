package com.dobong.dobong.inquiry;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * 질문 조회·저장
 */
public interface InquiryRepository extends JpaRepository<Inquiry, Long> {

    // 한 사람의 질문을 최신순으로 찾기 (id가 클수록 나중에 한 질문)
    List<Inquiry> findByUserIdOrderByIdDesc(Long userId);
    
}