package com.dobong.dobong.faq;

import com.dobong.dobong.inquiry.InquiryCategory;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

// 자주 묻는 질문 조회·저장
public interface FaqRepository extends JpaRepository<Faq, Long> {

    // 전체 FAQ를 최신순으로 찾기 (id가 클수록 나중에 등록한 FAQ)
    List<Faq> findAllByOrderByIdDesc();

    // 고른 파트의 FAQ만 최신순으로 찾기
    List<Faq> findByCategoryOrderByIdDesc(InquiryCategory category);
    
}