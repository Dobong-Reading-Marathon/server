-- V24: 가족 풀코스 대표·구성원 연결 (이슈 13, F-0203)
--
-- 1) enrollments.family_role: 가족 코스 참가의 역할. LEADER(대표) / MEMBER(구성원). 가족 코스가 아니면 null
--    enrollments.family_leader_enrollment_id: 구성원이 연결된 대표의 참가 id (같은 회차)
--    - 대표가 탈퇴해 참가가 지워지면 null (구성원은 "대표 없음"으로 남음)
--    - 대표·구성원 검사(같은 회차, 같은 코스, 인원)는 서비스에서 대표 행을 잠그고 함
--    - 이미 가족 코스에 신청한 참가는 모두 대표로 봄
-- 2) 수집·이용 동의문 3번: "서비스 이용 과정에서 생성되는 정보"에 가족 풀코스 대표자 추가
--    - 시행일 = 이 마이그레이션을 실행한 날(한국 날짜). 2번은 고치지 않음
-- 3) 처리방침 전문 1번 제1조 표도 같게 고침 (시행일 2027-01-01 전이라 고침)

-- 1) 가족 연결
ALTER TABLE enrollments
    ADD COLUMN family_role VARCHAR(10),
    ADD COLUMN family_leader_enrollment_id BIGINT REFERENCES enrollments (id) ON DELETE SET NULL,
    ADD CONSTRAINT enrollments_family_role_check CHECK (family_role IN ('LEADER', 'MEMBER')),
    -- 대표 연결은 구성원만, 자기 자신은 안 됨
    ADD CONSTRAINT enrollments_family_leader_check CHECK (
        family_leader_enrollment_id IS NULL
        OR (family_role = 'MEMBER' AND family_leader_enrollment_id <> id));

CREATE INDEX enrollments_family_leader_idx ON enrollments (family_leader_enrollment_id)
    WHERE family_leader_enrollment_id IS NOT NULL;

UPDATE enrollments e
SET family_role = 'LEADER'
FROM courses c
WHERE c.id = e.course_id AND c.is_family = TRUE;

-- 2) 수집·이용 동의문 3번 (2번과 같고 2번 절만 다름)
INSERT INTO consent_forms (version, effective_from)
VALUES (3, (now() AT TIME ZONE 'Asia/Seoul')::date);

INSERT INTO consent_form_sections (version, sort_order, title, body)
SELECT 3, sort_order, title,
       CASE WHEN sort_order = 2
            THEN replace(body, '참가 회차 및 코스,', '참가 회차 및 코스(가족 풀코스는 가족 대표자),')
            ELSE body END
FROM consent_form_sections
WHERE version = 2;

DO $$
BEGIN
    IF (SELECT count(*) FROM consent_form_sections WHERE version = 3) <> 4
       OR NOT EXISTS (SELECT 1 FROM consent_form_sections
                      WHERE version = 3 AND sort_order = 2 AND body LIKE '%(가족 풀코스는 가족 대표자)%') THEN
        RAISE EXCEPTION 'V24: 동의문 2번 문안이 예상과 다릅니다. 확인 후 다시 실행하세요.';
    END IF;
END $$;

-- 3) 처리방침 전문 1번 제1조 표
DO $$
DECLARE
    old_text CONSTANT TEXT := '(서비스 이용 과정에서 생성되는 정보) 참가 회차 및 코스,';
    new_text CONSTANT TEXT := '(서비스 이용 과정에서 생성되는 정보) 참가 회차 및 코스(가족 풀코스는 가족 대표자),';
    body TEXT;
BEGIN
    SELECT content INTO body FROM privacy_policies WHERE version = 1;
    IF body IS NULL
       OR (length(body) - length(replace(body, old_text, ''))) / length(old_text) <> 1 THEN
        RAISE EXCEPTION 'V24: 처리방침 1번 제1조 처리항목이 예상과 다릅니다. 확인 후 다시 실행하세요.';
    END IF;

    UPDATE privacy_policies SET content = replace(content, old_text, new_text) WHERE version = 1;
END $$;
