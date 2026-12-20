package com.dobong.dobong.notification;

import com.dobong.dobong.auth.AuthPrincipal;
import com.dobong.dobong.notification.dto.NotificationListResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 심사 결과 알림 API (F-0407).
 * 참가자가 종 아이콘에서 알림을 보고 읽음 처리한다.
 */
@RestController
@RequestMapping("/api/notifications")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationService notificationService;

    // 내 알림 목록(최신순)과 안 읽은 개수
    @GetMapping
    public NotificationListResponse getMyNotifications(
            // 로그인한 사용자
            @AuthenticationPrincipal AuthPrincipal principal) {
        return notificationService.getMyNotifications(principal.userId());
    }

    // 알림 읽음 처리. 성공하면 내용 없이 204
    @PatchMapping("/{id}/read")
    public ResponseEntity<Void> markAsRead(
            // 로그인한 사용자
            @AuthenticationPrincipal AuthPrincipal principal,
            // 주소의 {id} (알림 id)
            @PathVariable Long id) {
        notificationService.markAsRead(principal.userId(), id);
        return ResponseEntity.noContent().build();
    }
}