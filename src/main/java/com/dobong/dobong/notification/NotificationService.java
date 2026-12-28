package com.dobong.dobong.notification;

import com.dobong.dobong.common.ApiException;
import com.dobong.dobong.notification.dto.NotificationListResponse;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 심사 결과 알림 (F-0407), 완주 승인 알림 (F-0803), 문의 답변 알림 (FAQ 게시판).
 * 사서가 승인·보완요청·완주 승인하거나 문의에 답변하면 알림을 저장하고,
 * 참가자는 목록을 보고 읽음 처리한다.
 */
@Service
@RequiredArgsConstructor
public class NotificationService {

    private static final String INQUIRY_ANSWERED_MESSAGE = "문의하신 질문에 답변이 등록되었어요.";

    private final NotificationRepository notificationRepository;

    // 알림 저장 (승인·보완요청은 AdminSubmissionService, 완주 승인은 CompletionApprovalService에서 부름)
    // 완주 승인 알림은 readingLogId가 null
    @Transactional
    public void create(Long userId, Long readingLogId, NotificationType type, String message) {
        notificationRepository.save(
                Notification.of(userId, readingLogId, type, message)
        );
    }

    // 문의 답변 알림 저장 (AdminInquiryService에서 부름). userId는 질문한 참가자
    @Transactional
    public void createInquiryAnswered(Long userId, Long inquiryId) {
        notificationRepository.save(
                Notification.ofInquiry(userId, inquiryId, INQUIRY_ANSWERED_MESSAGE)
        );
    }

    // 내 알림 목록(최신순)과 안 읽은 개수
    @Transactional(readOnly = true)
    public NotificationListResponse getMyNotifications(Long userId) {
        List<NotificationListResponse.Item> items = notificationRepository
                .findByUserIdOrderByCreatedAtDesc(userId)
                .stream()
                .map(NotificationListResponse.Item::from)   // 엔티티를 응답 모양으로 바꿈
                .toList();

        long unreadCount = notificationRepository.countByUserIdAndReadFalse(userId);

        return new NotificationListResponse(unreadCount, items);
    }

    // 읽음 처리. 내 알림이 아니면 없는 것과 같게 404
    @Transactional
    public void markAsRead(Long userId, Long notificationId) {
        Notification notification = notificationRepository
                .findByIdAndUserId(notificationId, userId)
                .orElseThrow(() -> ApiException.notFound(
                        "NOTIFICATION_NOT_FOUND", "알림을 찾을 수 없습니다."));

        // @Transactional 안에서 값을 바꾸면 메서드가 끝날 때 자동으로 저장됨
        notification.markAsRead();
    }
}