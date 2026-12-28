package com.dobong.dobong.notification.dto;

import com.dobong.dobong.notification.Notification;
import com.dobong.dobong.notification.NotificationType;
import java.time.Instant;
import java.util.List;

/**
 * 내 알림 목록 (F-0407). 최신순.
 *
 * @param unreadCount   안 읽은 알림 개수 (종 아이콘 숫자)
 * @param notifications 알림 목록. 없으면 빈 목록
 */
public record NotificationListResponse(long unreadCount, List<Item> notifications) {

    /**
     * 알림 한 건
     *
     * @param readingLogId 알림을 누르면 이동할 독서기록 id. 완주 승인·문의 답변 알림이면 null
     * @param inquiryId    알림을 누르면 이동할 문의 id. 문의 답변 알림이 아니면 null
     */
    public record Item(
            Long id,
            Long readingLogId,
            Long inquiryId,
            NotificationType type,
            String message,
            boolean read,
            Instant createdAt
    ) {
        // 엔티티 -> 응답으로 바꾸기
        public static Item from(Notification n) {
            return new Item(
                    n.getId(),
                    n.getReadingLogId(), // 기록 id
                    n.getInquiryId(),    // 문의 id
                    n.getType(),         // 종류
                    n.getMessage(),      // 메시지
                    n.isRead(),          // 읽음 여부
                    n.getCreatedAt()     // 만든 시각
            );
        }
    }
}