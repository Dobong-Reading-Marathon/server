package com.dobong.dobong.faq;

import com.dobong.dobong.faq.dto.FaqCreateRequest;
import com.dobong.dobong.faq.dto.FaqCreateResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * FAQ 게시판의 자주 묻는 질문 (관리자).
 */
@Service
@RequiredArgsConstructor
public class AdminFaqService {

    private final FaqRepository faqRepository;

    // 자주 묻는 질문 등록
    @Transactional
    public FaqCreateResponse create(FaqCreateRequest request) {
        Faq faq = faqRepository.save(
                Faq.of(request.category(), request.question(), request.answer())
        );
        return new FaqCreateResponse(faq.getId());
    }
}