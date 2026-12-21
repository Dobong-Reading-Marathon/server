-- V20: 독서기록의 작성중(DRAFT)을 저장(SAVED)으로 합침 (F-0405, 1117 회의)
--
-- 바뀐 규칙
--   저장(SAVED): 제출하지 않은 기록. 쪽수에 반영되고, 고치거나 지울 수 있음
--   제출: 서평이 500자 이상인 기록만 받음. 제출하면 심사 대기(SUBMITTED)
-- 작성중과 저장은 쪽수 집계에서 똑같이 셌으므로 집계 값은 바뀌지 않음

UPDATE reading_logs SET status = 'SAVED' WHERE status = 'DRAFT';

ALTER TABLE reading_logs ALTER COLUMN status SET DEFAULT 'SAVED';
