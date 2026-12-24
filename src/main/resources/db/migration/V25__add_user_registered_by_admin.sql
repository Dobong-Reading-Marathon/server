-- V25: 오프라인 접수자 등록 (이슈 8, F-0805)
--
-- users.registered_by_admin_id: 방문 신청서를 보고 회원을 만든 관리자 (admins.id)
-- - null이면 본인이 앱에서 가입
-- - 값이 있으면 서면 동의와 만 19세 이상 확인을 그 관리자가 했다는 기록
--   (동의 시각·성인 확인 시각 = 등록 시각, 동의 버전 = 등록 당시 동의문)
-- - 생년월일은 저장하지 않음 (12/21 도서관 답변)

ALTER TABLE users ADD COLUMN registered_by_admin_id BIGINT REFERENCES admins (id);
