-- V13: 관리자 계정 추가·비밀번호 변경·사용 중지
--
-- role: SUPER(최고 관리자) / STAFF(일반 관리자). 최고 관리자만 계정 추가·사용 중지·비밀번호 초기화
-- must_change_password, temp_password_expires_at: 임시 비밀번호 상태와 만료 시각 (참가자 V1, V12와 같은 방식)
--   환경변수로 만든 첫 관리자는 만료 없이 첫 로그인 때 변경
-- created_by: 이 계정을 만든 관리자. 환경변수로 만든 계정은 NULL
-- disabled_at, disabled_by: 사용 중지 시각과 관리자. NULL이면 사용 중. 다시 사용하면 NULL로
-- last_login_at: 마지막 로그인 시각. 오래 안 쓴 계정을 찾을 때
-- 관리자 계정은 지우지 않음 (승인·심사·초기화 기록이 admins.id를 참조). 그래서 위 참조도 ON DELETE 없음

ALTER TABLE admins
    ADD COLUMN role                     VARCHAR(10) NOT NULL DEFAULT 'STAFF',
    ADD COLUMN must_change_password     BOOLEAN     NOT NULL DEFAULT FALSE,
    ADD COLUMN temp_password_expires_at TIMESTAMPTZ,
    ADD COLUMN created_by               BIGINT REFERENCES admins (id),
    ADD COLUMN disabled_at              TIMESTAMPTZ,
    ADD COLUMN disabled_by              BIGINT REFERENCES admins (id),
    ADD COLUMN last_login_at            TIMESTAMPTZ,
    ADD CONSTRAINT admins_role_check CHECK (role IN ('SUPER', 'STAFF'));

-- 지금 있는 관리자(환경변수로 만든 첫 관리자)는 최고 관리자로
UPDATE admins SET role = 'SUPER';
