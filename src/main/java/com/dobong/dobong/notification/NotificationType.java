package com.dobong.dobong.notification;

/**
 * 알림 종류 (F-0407, F-0803, FAQ 게시판).
 * DB notifications.type 값과 글자가 똑같아야 한다 (V28 CHECK 조건).
 */

public enum NotificationType {
    APPROVED, // 승인
    REVISION_REQUESTED, // 보완 요청
    COMPLETION_APPROVED, // 완주 승인
    INQUIRY_ANSWERED // 문의 답변 등록
}