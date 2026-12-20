-- 확인한 대출 권수 저장·수정 (F-0803), 완주 판정에 대출 권수 포함 (F-0601)
-- 관리자가 대출 권수를 확인한 때의 예상 대출 권수(내 서재에 등록한 책 수)와 확인 시각을 남긴다.
-- 판정에는 "지금 예상 대출 권수 + (확인한 대출 권수 - 확인 당시 예상 대출 권수)"를 쓴다.
-- 그래서 확인 뒤에 참가자가 책을 더 등록해도 판정 값이 따라 올라간다.
ALTER TABLE enrollments
    ADD COLUMN verified_loan_expected INTEGER,
    ADD COLUMN verified_loan_at       TIMESTAMPTZ;

-- 이미 승인한 참가 신청은 확인 당시 예상 값을 모른다. 승인 시각만 확인 시각으로 채운다
UPDATE enrollments
   SET verified_loan_at = approved_at
 WHERE verified_loan_count IS NOT NULL;

ALTER TABLE enrollments
    ADD CONSTRAINT enrollments_verified_loan_check
        CHECK (verified_loan_count IS NULL OR verified_loan_count >= 0),
    ADD CONSTRAINT enrollments_verified_loan_expected_check
        CHECK (verified_loan_expected IS NULL OR verified_loan_expected >= 0);
