package com.dobong.dobong.faq;

import com.dobong.dobong.faq.dto.FaqResponse;
import com.dobong.dobong.inquiry.InquiryCategory;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

// FAQ 게시판의 자주 묻는 질문 API (참가자)
@RestController
@RequestMapping("/api/faqs")
@RequiredArgsConstructor
public class FaqController {

    private final FaqService faqService;

    // 자주 묻는 질문 목록 보기. 등록된 FAQ가 없으면 빈 목록
    @GetMapping
    public List<FaqResponse> getFaqs(
            // 고른 질문 파트. 안 보내면 전체
            @RequestParam(required = false) InquiryCategory category) {
        return faqService.getFaqs(category);
    }
}