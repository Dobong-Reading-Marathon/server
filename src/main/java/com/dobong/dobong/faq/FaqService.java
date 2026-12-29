package com.dobong.dobong.faq;

import com.dobong.dobong.faq.dto.FaqResponse;
import com.dobong.dobong.inquiry.InquiryCategory;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// FAQ 게시판의 자주 묻는 질문 (참가자)

@Service
@RequiredArgsConstructor
public class FaqService{

    private final FaqRepository faqRepository;

    // 자주 묻는 질문 목록 ( 최신순 ) , category가 null 이면 전체
    @Transactional(readOnly = true)
    public List<FaqResponse> getFaqs(InquiryCategory category){
        
        // 파트를 안 골랐으면 전체, 골랐으면 그 파트만 찾기
        List<Faq> faqs = category == null
                ? faqRepository.findAllByOrderByIdDesc()
                : faqRepository.findByCategoryOrderByIdDesc(category);

        // 찾은 FAQ를 하나씩 응답 모양으로 바꾸기
        return faqs.stream()
                .map(FaqResponse::of)
                .toList();
    }

}