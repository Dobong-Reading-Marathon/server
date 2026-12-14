-- V11: 가족 풀코스 복구 (도서관 요청, 12/14)
--
-- V9에서 지운 "풀코스(가족)"을 다시 넣습니다. V9는 이미 실행된 파일이라 고치지 않습니다.
-- 대상: 2027년 1회차(모든 환경), 2026년 99회차(시연 회차, local·dev에만 있음)
-- 값은 V6과 같음: 42,195쪽, 120권, 서평 15편, 순서 5 (풀코스(개인) 다음, 고수코스 앞)
-- 이미 가족 코스가 있는 회차는 건너뜀
-- V9에서 풀코스(개인)으로 옮긴 신청은 되돌리지 않음 (로컬·데모 데이터뿐이고, 원래 가족 코스였는지 구분할 수 없음)

INSERT INTO courses (round_id, name, is_family, target_pages, target_books, target_reviews, sort_order)
SELECT r.id, '풀코스(가족)', TRUE, 42195, 120, 15, 5
FROM rounds r
WHERE ((r.year = 2027 AND r.round_no = 1) OR (r.year = 2026 AND r.round_no = 99))
  AND NOT EXISTS (SELECT 1 FROM courses c WHERE c.round_id = r.id AND c.is_family = TRUE);
