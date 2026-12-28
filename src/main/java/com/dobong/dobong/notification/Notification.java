package com.dobong.dobong.notification;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 알림 한 건 (notifications, V18, F-0407)
 * 사서가 독서기록을 승인·보완요청하거나 완주를 승인하면(F-0803) 그 참가자에게 하나 만들어진다.
 * 관리자가 문의에 답변을 달면 질문한 참가자에게도 하나 만들어진다 (V27, FAQ 게시판).
 */
@Entity
@Table(name = "notifications")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Notification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 알림을 받는 참가자
    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;

    // 심사 결과가 나온 독서기록. 알림을 누르면 이 기록 상세로 이동. 완주 승인·문의 답변 알림이면 null
    @Column(name = "reading_log_id", updatable = false)
    private Long readingLogId;

    // 답변이 달린 문의. 문의 답변 알림일 때만 값이 있고, 나머지 알림이면 null
    @Column(name = "inquiry_id", updatable = false)
    private Long inquiryId;

    // 승인(APPROVED) / 보완요청(REVISION_REQUESTED) / 완주 승인(COMPLETION_APPROVED)
    // / 문의 답변(INQUIRY_ANSWERED). DB에는 글자로 저장
    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, updatable = false)
    private NotificationType type;

    // 화면에 보여 줄 문장
    @Column(name = "message", nullable = false, updatable = false)
    private String message;

    // 읽음 여부. 처음엔 false, 참가자가 누르면 true (getter는 isRead())
    @Column(name = "is_read", nullable = false)
    private boolean read;

    // 알림이 만들어진 시각 (목록 최신순 정렬 기준)
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    // 알림 만들 때 쓰는 메서드. id는 DB가 정한다
    public static Notification of(Long userId, Long readingLogId, NotificationType type, String message) {
        Notification notification = new Notification();
        notification.userId = userId;
        notification.readingLogId = readingLogId;
        notification.type = type;
        notification.message = message;
        notification.read = false;
        notification.createdAt = Instant.now();
        return notification;
    }

    // 문의 답변 알림 만들 때 쓰는 메서드. 독서기록 대신 문의 id를 넣는다
    public static Notification ofInquiry(Long userId, Long inquiryId, String message) {
        Notification notification = of(userId, null, NotificationType.INQUIRY_ANSWERED, message);
        notification.inquiryId = inquiryId;
        return notification;
    }

    // 읽음 처리. 이미 읽은 알림이면 그대로 true
    public void markAsRead() {
        this.read = true;
    }
}