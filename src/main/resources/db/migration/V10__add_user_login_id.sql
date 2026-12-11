-- V10: 로그인 아이디 (2차 회의 11/17: 로그인은 아이디로, 전화번호는 참가자 식별용)
--
-- 1. 칸 추가 → 2. 기존 회원은 'user' + 회원번호로 채움 (지금은 테스트·시연 계정뿐) → 3. 필수, 중복 불가, 형식 검사
-- 형식은 LoginIds와 같음: 영문 소문자로 시작, 영문 소문자·숫자·밑줄, 4~20자
-- 제약 이름(users_login_id_key)은 AuthService가 중복 가입을 구분할 때 씀. 바꾸지 말 것

ALTER TABLE users ADD COLUMN login_id VARCHAR(20);

UPDATE users SET login_id = 'user' || id;

ALTER TABLE users ALTER COLUMN login_id SET NOT NULL;
ALTER TABLE users ADD CONSTRAINT users_login_id_key UNIQUE (login_id);
ALTER TABLE users ADD CONSTRAINT users_login_id_format CHECK (login_id ~ '^[a-z][a-z0-9_]{3,19}$');
