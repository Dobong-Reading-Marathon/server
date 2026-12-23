-- 시연·테스트용 회차 (F-0201). local과 dev에서만 실행 (application-local.yml 의 spring.flyway.locations)
-- 운영(prod) 설정에는 db/seed 폴더를 절대 넣지 말 것
--
-- 2027 회차는 2027년 2월부터 신청이 가능해서, 개발·시연 중에도 참가 신청을 해 볼 수 있게 따로 둔 회차.
-- 날짜를 고정하지 않고 이 파일이 실행되는 날 기준으로 계산 (7일 전 ~ 1년 뒤). 고정 날짜는 시간이 지나면 다시 신청을 못 하게 되기 때문.
-- R__(반복) 마이그레이션이라 V 번호를 쓰지 않고, 이 파일 내용이 바뀔 때만 다시 실행됨.
-- 이미 있으면 건너뜀.
-- 코스는 2027 회차와 같은 구성 (V22, 12/23). 이미 있던 시연 회차는 V22가 바꿈

INSERT INTO rounds (round_no, year, start_date, end_date, apply_start, apply_end)
VALUES (99, 2026, CURRENT_DATE - 7, CURRENT_DATE + 365, CURRENT_DATE - 7, CURRENT_DATE + 365)
ON CONFLICT (year, round_no) DO NOTHING;

INSERT INTO courses (round_id, name, is_family, target_pages, target_books, target_reviews, sort_order)
SELECT r.id, c.name, c.is_family, c.target_pages, c.target_books, c.target_reviews, c.sort_order
FROM rounds r
CROSS JOIN (VALUES
    ('걷기코스(5km)',       FALSE, 0,  20,  5, 1),
    ('단축코스(10km)',      FALSE, 0,  40, 10, 2),
    ('하프코스(20km)',      FALSE, 0,  70, 20, 3),
    ('풀코스(42km, 개인)', FALSE, 0, 140, 30, 4),
    ('풀코스(42km, 가족)', TRUE,  0, 140, 30, 5)
) AS c (name, is_family, target_pages, target_books, target_reviews, sort_order)
WHERE r.year = 2026 AND r.round_no = 99
  AND NOT EXISTS (SELECT 1 FROM courses WHERE round_id = r.id);
