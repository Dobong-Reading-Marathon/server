-- V17: 회차·코스 값 검사 (F-0806 회차 관리)
--
-- 관리자가 화면에서 새 회차를 만들게 되어, 서버 검사에 더해 DB에서도 잘못된 값을 막음
-- 기존 데이터(V6 2027 회차, 시연 회차)는 모두 만족함
-- 쪽수 0은 허용 (0 = 쪽수 기준 없음, 2027 안내문에는 쪽수 기준이 없음)

ALTER TABLE rounds
    ADD CONSTRAINT rounds_period_check CHECK (start_date <= end_date),
    ADD CONSTRAINT rounds_apply_check CHECK (apply_start IS NULL OR apply_end IS NULL OR apply_start <= apply_end),
    ADD CONSTRAINT rounds_apply_end_check CHECK (apply_end IS NULL OR apply_end <= end_date);

ALTER TABLE courses
    ADD CONSTRAINT courses_targets_check CHECK (target_pages >= 0 AND target_books >= 0 AND target_reviews >= 0),
    ADD CONSTRAINT courses_sort_order_check CHECK (sort_order >= 0);
