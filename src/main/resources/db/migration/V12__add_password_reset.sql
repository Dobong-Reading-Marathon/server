-- V12: 비밀번호 재설정 (F-0105)
--
-- users
--   temp_password_expires_at: 임시 비밀번호 만료 시각. 관리자가 초기화하면 3일 뒤, 참가자가 비밀번호를 바꾸면 NULL
--   password_reset_at, password_reset_by: 마지막으로 초기화한 시각과 관리자 (admins.id)
-- auth_sessions
--   password_change_required: 임시 비밀번호로 로그인한 세션. 비밀번호를 바꾸기 전까지 비밀번호 변경·내 정보·로그아웃만 가능
-- must_change_password(임시 비밀번호 상태)는 V1에 이미 있음

ALTER TABLE users
    ADD COLUMN temp_password_expires_at TIMESTAMPTZ,
    ADD COLUMN password_reset_at        TIMESTAMPTZ,
    ADD COLUMN password_reset_by        BIGINT REFERENCES admins (id);

ALTER TABLE auth_sessions
    ADD COLUMN password_change_required BOOLEAN NOT NULL DEFAULT FALSE;
