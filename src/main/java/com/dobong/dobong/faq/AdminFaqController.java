package com.dobong.dobong.faq;

import com.dobong.dobong.faq.dto.FaqCreateRequest;
import com.dobong.dobong.faq.dto.FaqCreateResponse;
import com.dobong.dobong.faq.dto.FaqResponse;
import com.dobong.dobong.faq.dto.FaqUpdateRequest;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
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

    // 자주 묻는 질문 목록
    @GetMapping
    public List<FaqResponse> getFaqs() {
        return adminFaqService.getFaqs();
    }

    // 자주 묻는 질문 등록. 성공하면 201
    @PostMapping
    public ResponseEntity<FaqCreateResponse> create(
            // 질문 파트, 질문, 답변
            @Valid @RequestBody FaqCreateRequest request) {
        FaqCreateResponse response = adminFaqService.create(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    // 자주 묻는 질문 수정. 성공하면 204
    @PatchMapping("/{id}")
    public ResponseEntity<Void> update(
            @PathVariable Long id,
            @Valid @RequestBody FaqUpdateRequest request) {
        adminFaqService.update(id, request);
        return ResponseEntity.noContent().build();
    }

    // 자주 묻는 질문 삭제. 성공하면 204
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        adminFaqService.delete(id);
        return ResponseEntity.noContent().build();
    }
}