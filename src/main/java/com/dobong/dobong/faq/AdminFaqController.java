package com.dobong.dobong.faq;

import com.dobong.dobong.faq.dto.FaqCreateRequest;
import com.dobong.dobong.faq.dto.FaqCreateResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * FAQ 게시판의 자주 묻는 질문 API (관리자).
 */
@RestController
@RequestMapping("/api/admin/faqs")
@RequiredArgsConstructor
public class AdminFaqController {

    private final AdminFaqService adminFaqService;

    // 자주 묻는 질문 등록. 성공하면 201
    @PostMapping
    public ResponseEntity<FaqCreateResponse> create(
            // 질문 파트, 질문, 답변
            @Valid @RequestBody FaqCreateRequest request) {
        FaqCreateResponse response = adminFaqService.create(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }
}