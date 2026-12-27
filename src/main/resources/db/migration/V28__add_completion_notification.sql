-- V28: 완주 승인 알림 (F-0803)
--
-- 사서가 완주를 승인하면 그 참가자에게 알림 한 줄 (type = COMPLETION_APPROVED)
-- 독서기록 한 건이 아니라 참가 전체에 대한 알림이라 reading_log_id는 NULL (V27에서 NULL 허용)

ALTER TABLE notifications DROP CONSTRAINT notifications_type_check;
ALTER TABLE notifications ADD CONSTRAINT notifications_type_check
    CHECK (type IN ('APPROVED', 'REVISION_REQUESTED', 'INQUIRY_ANSWERED', 'COMPLETION_APPROVED'));
