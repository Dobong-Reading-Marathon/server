-- V22: 2027 회차·코스를 도서관 안내문대로 변경 (16번, 12/21 도서관 답변)
--
-- 일정: 운영 2027-01-04 ~ 11-30, 신청 03-02 ~ 06-30 (기록 제출 마감 = 운영 종료일)
-- 코스: 이름에 거리 표기, 쪽수 기준 없음(0), 완주는 권수 + 서평 편수
--   걷기코스(5km) 20권/5편, 단축코스(10km) 40/10, 하프코스(20km) 70/20,
--   풀코스(42km, 개인) 140/30, 풀코스(42km, 가족) 140/30
-- 고수코스 삭제. 고수코스 신청은 풀코스(42km, 개인)로 옮김 (12/23 결정)
--   - 코스 변경 이력에서 고수코스는 풀코스(개인)로 바꿈. 바꾼 뒤 전후 코스가 같아지는 이력은 지움
-- 시연 회차(2026/99, local·dev에만 있음)도 같은 코스 구성으로 바꿈. 날짜는 그대로
-- 2027 회차가 예상과 다르면(코스가 없거나 이름이 바뀜) 오류로 멈춤. 아무것도 바뀌지 않음

DO $$
DECLARE
    target RECORD;
    rid BIGINT;
    full_id BIGINT;
    gosu_id BIGINT;
    moved INT;
    names TEXT;
BEGIN
    FOR target IN
        SELECT * FROM (VALUES (2027, 1, TRUE), (2026, 99, FALSE)) AS t (year, round_no, required)
    LOOP
        SELECT id INTO rid FROM rounds WHERE year = target.year AND round_no = target.round_no;
        IF rid IS NULL THEN
            IF target.required THEN
                RAISE EXCEPTION 'V22: % 회차가 없습니다', target.year;
            END IF;
            CONTINUE;
        END IF;

        -- 1) 일정 (2027 회차만)
        IF target.year = 2027 THEN
            UPDATE rounds
               SET start_date = DATE '2027-01-04', end_date = DATE '2027-11-30',
                   apply_start = DATE '2027-03-02', apply_end = DATE '2027-06-30'
             WHERE id = rid;
        END IF;

        -- 2) 고수코스 신청을 풀코스(개인)으로 옮기고 삭제
        SELECT id INTO full_id FROM courses WHERE round_id = rid AND name = '풀코스(개인)';
        SELECT id INTO gosu_id FROM courses WHERE round_id = rid AND name = '고수코스';
        IF gosu_id IS NOT NULL THEN
            IF full_id IS NULL THEN
                RAISE EXCEPTION 'V22: % 회차에 풀코스(개인)이 없어 고수코스 신청을 옮길 수 없습니다', target.year;
            END IF;
            UPDATE enrollments SET course_id = full_id WHERE course_id = gosu_id;
            GET DIAGNOSTICS moved = ROW_COUNT;
            DELETE FROM enrollment_course_changes
             WHERE (from_course_id = gosu_id AND to_course_id = full_id)
                OR (from_course_id = full_id AND to_course_id = gosu_id);
            UPDATE enrollment_course_changes SET from_course_id = full_id WHERE from_course_id = gosu_id;
            UPDATE enrollment_course_changes SET to_course_id = full_id WHERE to_course_id = gosu_id;
            DELETE FROM courses WHERE id = gosu_id;
            RAISE NOTICE 'V22: % 회차 고수코스 삭제, 신청 %건을 풀코스(개인)으로 옮김', target.year, moved;
        END IF;

        -- 3) 이름·기준·순서
        UPDATE courses c
           SET name = v.new_name, is_family = v.is_family, target_pages = 0,
               target_books = v.books, target_reviews = v.reviews, sort_order = v.sort_order
          FROM (VALUES
                ('걷기코스',     '걷기코스(5km)',       FALSE,  20,  5, 1),
                ('단축코스',     '단축코스(10km)',      FALSE,  40, 10, 2),
                ('하프코스',     '하프코스(20km)',      FALSE,  70, 20, 3),
                ('풀코스(개인)', '풀코스(42km, 개인)', FALSE, 140, 30, 4),
                ('풀코스(가족)', '풀코스(42km, 가족)', TRUE,  140, 30, 5)
               ) AS v (old_name, new_name, is_family, books, reviews, sort_order)
         WHERE c.round_id = rid AND c.name = v.old_name;

        -- 4) 결과 확인 (2027 회차는 다르면 멈춤)
        SELECT string_agg(name, ',' ORDER BY sort_order, id) INTO names FROM courses WHERE round_id = rid;
        IF names IS DISTINCT FROM '걷기코스(5km),단축코스(10km),하프코스(20km),풀코스(42km, 개인),풀코스(42km, 가족)' THEN
            IF target.required THEN
                RAISE EXCEPTION 'V22: 2027 회차 코스가 예상과 다릅니다: %', names;
            END IF;
            RAISE NOTICE 'V22: 시연 회차 코스가 예상과 다릅니다 (건너뜀): %', names;
        END IF;
    END LOOP;
END $$;
