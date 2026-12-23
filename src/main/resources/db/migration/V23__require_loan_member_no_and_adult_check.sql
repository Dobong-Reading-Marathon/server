-- V23: 대출회원번호 필수, 만 19세 이상 확인 (이슈 17, 19)
--
-- 1) users.adult_confirmed_at: 가입할 때 "만 19세 이상입니다"에 체크한 시각
--    - 기존 회원은 null (확인 전 가입)
-- 2) 수집·이용 동의문 2번 추가
--    - 대출자번호를 선택 → 필수항목으로, 만 19세 이상 확인 여부·일시 추가. 선택항목은 독서 독려 알림만
--    - 시행일 = 이 마이그레이션을 실행한 날(한국 날짜). 배포한 날부터 새 가입자는 2번에 동의
--    - 1번은 고치지 않음 (1번에 동의한 회원의 기록 유지)
-- 3) 처리방침 전문 1번의 제1조 표(처리항목)를 같은 내용으로 고침
--    - 1번 시행일(2027-01-01) 전이라 새 버전을 만들지 않고 고침
--    - 운영 DB에는 2027-01-01 전에 배포해야 함. 그 뒤면 새 버전으로 바꿔야 함
-- 기존 회원의 대출회원번호는 채우지 않음 (칸은 null 허용 그대로)

-- 1) 성인 확인 시각
ALTER TABLE users ADD COLUMN adult_confirmed_at TIMESTAMPTZ;

-- 2) 수집·이용 동의문 2번
INSERT INTO consent_forms (version, effective_from)
VALUES (2, (now() AT TIME ZONE 'Asia/Seoul')::date);

INSERT INTO consent_form_sections (version, sort_order, title, body) VALUES
(2, 1, '1. 수집·이용 목적', '회원가입 및 관리, 민원처리, 소관업무 수행'),
(2, 2, '2. 수집 항목',
'(필수항목) 성명, 휴대폰번호, 아이디, 비밀번호, 대출자번호, 만 19세 이상 확인 여부 및 일시, 개인정보 수집 및 이용 동의 여부 및 일시
(선택항목) 독서 독려 알림 수신 동의 여부 및 일시
(서비스 이용 과정에서 생성되는 정보) 참가 회차 및 코스, 등록한 도서 및 도서 등록번호, 독서기록(읽은 쪽수, 읽은 날짜, 마음에 드는 글귀, 서평)'),
(2, 3, '3. 보유 및 이용 기간', '회원 탈퇴 시까지'),
(2, 4, '4. 동의를 거부할 권리와 불이익',
'개인정보 수집·이용에 동의하지 않을 권리가 있습니다. 다만 필수항목에 동의하지 않으면 앱으로 회원가입과 참가 신청을 할 수 없으며, 종합자료실 방문 신청은 가능합니다.
선택항목(독서 독려 알림 수신)은 동의하지 않아도 서비스 이용에 제한이 없습니다.');

-- 3) 처리방침 전문 1번 제1조 표
-- 바꿀 글이 정확히 한 번씩 있는지 확인하고 바꿈. 없으면 멈춤 (문안이 예상과 다름)
DO $$
DECLARE
    old_required CONSTANT TEXT := '(필수항목) 성명, 휴대폰번호, 아이디, 비밀번호, 개인정보 수집 및 이용 동의 여부 및 일시';
    new_required CONSTANT TEXT := '(필수항목) 성명, 휴대폰번호, 아이디, 비밀번호, 대출자번호, 만 19세 이상 확인 여부 및 일시, 개인정보 수집 및 이용 동의 여부 및 일시';
    old_optional CONSTANT TEXT := '(선택항목) 대출자번호, 독서 독려 알림 수신 동의 여부 및 일시';
    new_optional CONSTANT TEXT := '(선택항목) 독서 독려 알림 수신 동의 여부 및 일시';
    body TEXT;
BEGIN
    SELECT content INTO body FROM privacy_policies WHERE version = 1;
    IF body IS NULL THEN
        RAISE EXCEPTION 'V23: 처리방침 1번이 없습니다.';
    END IF;
    IF (length(body) - length(replace(body, old_required, ''))) / length(old_required) <> 1
       OR (length(body) - length(replace(body, old_optional, ''))) / length(old_optional) <> 1 THEN
        RAISE EXCEPTION 'V23: 처리방침 1번 제1조 처리항목이 예상과 다릅니다. 확인 후 다시 실행하세요.';
    END IF;

    UPDATE privacy_policies
    SET content = replace(replace(content, old_required, new_required), old_optional, new_optional)
    WHERE version = 1;
END $$;
