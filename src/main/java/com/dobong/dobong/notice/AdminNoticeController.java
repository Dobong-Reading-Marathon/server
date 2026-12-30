package com.dobong.dobong.notice;

import com.dobong.dobong.notice.dto.NoticeCreateRequest;
import com.dobong.dobong.notice.dto.NoticeCreateResponse;
import com.dobong.dobong.notice.dto.NoticeUpdateRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;


// 공지사항 API (관리자)
@RestController
@RequestMapping("/api/admin/notices")
@RequiredArgsConstructor
public class AdminNoticeController {

    private final AdminNoticeService adminNoticeService;

    // 공지사항 등록
    @PostMapping
    public ResponseEntity<NoticeCreateResponse> create(
            @Valid @RequestBody NoticeCreateRequest request) {
        NoticeCreateResponse response = adminNoticeService.create(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    // 공지사항 수정
    @PatchMapping("/{id}")
    public ResponseEntity<Void> update(
            @PathVariable Long id,
            @Valid @RequestBody NoticeUpdateRequest request) {
        adminNoticeService.update(id, request);
        return ResponseEntity.noContent().build();
    }

    // 공지사항 삭제
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        adminNoticeService.delete(id);
        return ResponseEntity.noContent().build();
    }

}