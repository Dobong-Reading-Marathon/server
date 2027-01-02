-- V32: 확인한 누적 쪽수 저장·수정 (관리자 쪽수 보정)
--
-- 관리자가 확인한 누적 쪽수, 확인 당시 앱에 기록한 누적 쪽수, 확인 시각을 남긴다. 세 칸은 함께 채우거나 함께 비운다
-- 관리자 화면에는 "지금 누적 쪽수 + (확인한 쪽수 - 확인 당시 누적 쪽수)"를 쓴다
-- 그래서 확인 뒤에 참가자가 기록을 더 써도 쪽수가 따라 올라간다. 참가자 화면에는 쓰지 않는다
ALTER TABLE enrollments
    ADD COLUMN verified_pages          INTEGER,
    ADD COLUMN verified_pages_expected INTEGER,
    ADD COLUMN verified_pages_at       TIMESTAMPTZ,
    ADD CONSTRAINT enrollments_verified_pages_check
        CHECK (verified_pages >= 0 AND verified_pages_expected >= 0),
    ADD CONSTRAINT enrollments_verified_pages_together_check
        CHECK (num_nonnulls(verified_pages, verified_pages_expected, verified_pages_at) IN (0, 3));
