package com.dobong.dobong.inquiry;

import com.dobong.dobong.auth.AuthPrincipal;
import com.dobong.dobong.inquiry.dto.InquiryCreateRequest;
import com.dobong.dobong.inquiry.dto.InquiryCreateResponse;
import com.dobong.dobong.inquiry.dto.MyInquiryResponse;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * FAQ 게시판의 직접 질의응답 API (참가자).
 */
@RestController
@RequestMapping("/api/inquiries")
@RequiredArgsConstructor
public class InquiryController {

    private final InquiryService inquiryService;

    // 질문 남기기. 성공하면 201
    @PostMapping
    public ResponseEntity<InquiryCreateResponse> create(
            // 로그인한 사용자
            @AuthenticationPrincipal AuthPrincipal principal,
            // 질문 파트와 내용
            @Valid @RequestBody InquiryCreateRequest request) {
        InquiryCreateResponse response = inquiryService.create(principal.userId(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    // 내가 한 질문 보기. 질문이 없으면 빈 목록
    @GetMapping
    public List<MyInquiryResponse> getMyInquiries(
            // 로그인한 사용자
            @AuthenticationPrincipal AuthPrincipal principal) {
        return inquiryService.getMyInquiries(principal.userId());
    }
}