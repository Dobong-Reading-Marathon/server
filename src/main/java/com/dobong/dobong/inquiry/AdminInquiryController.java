package com.dobong.dobong.inquiry;

import com.dobong.dobong.admin.AdminPrincipal;
import com.dobong.dobong.inquiry.dto.AdminInquiryResponse;
import com.dobong.dobong.inquiry.dto.InquiryAnswerRequest;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * FAQ 게시판의 직접 질의응답 API (관리자).
 */
@RestController
@RequestMapping("/api/admin/inquiries")
@RequiredArgsConstructor
public class AdminInquiryController {

    private final AdminInquiryService adminInquiryService;

    // 들어온 질문 보기. 질문이 없으면 빈 목록
    @GetMapping
    public List<AdminInquiryResponse> getInquiries(
            // true면 답변한 질문만, false면 답변 안 된 질문만, 안 보내면 전체
            @RequestParam(required = false) Boolean answered) {
        return adminInquiryService.getInquiries(answered);
    }

    // 답변 달기. 성공하면 내용 없이 204
    @PatchMapping("/{id}/answer")
    public ResponseEntity<Void> answer(@AuthenticationPrincipal AdminPrincipal admin,
            @PathVariable Long id,
            @Valid @RequestBody InquiryAnswerRequest request) {
        adminInquiryService.answer(id, admin.adminId(), request);
        return ResponseEntity.noContent().build();
    }
}