-- V17: 관리자 회차·코스 관리(F-0806)용 제약조건
--
-- 지금까지 회차와 코스는 버전 파일로만 넣었습니다. 이제 관리자가 화면에서 추가·수정하므로 잘못된 값을 DB에서도 막습니다.
-- 서비스(AdminRoundService)에서 먼저 검사하고, 이 제약조건은 동시 요청이나 직접 SQL로 넣은 값을 막는 마지막 확인입니다.
--
-- 1. 같은 회차에 같은 이름의 코스는 하나 (V6, V11, 시연 회차 모두 이름이 다름)
-- 2. 운영 기간: 시작일 <= 종료일
-- 3. 참가 신청 기간: 둘 다 있으면 시작일 <= 마감일
-- 4. 완주 기준: 쪽수 1 이상, 권수·서평 편수 0 이상, 순서 0 이상

ALTER TABLE courses
    ADD CONSTRAINT courses_round_name_unique UNIQUE (round_id, name),
    ADD CONSTRAINT courses_targets_check CHECK (
        target_pages >= 1 AND target_books >= 0 AND target_reviews >= 0 AND sort_order >= 0
    );

ALTER TABLE rounds
    ADD CONSTRAINT rounds_period_check CHECK (start_date <= end_date),
    ADD CONSTRAINT rounds_apply_period_check CHECK (
        apply_start IS NULL OR apply_end IS NULL OR apply_start <= apply_end
    );
