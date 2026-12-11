-- V9: 가족 풀코스 삭제 (2차 회의 11/17 결정, F-0203 미개발)
--
-- V6은 이미 실행된 파일이라 고치지 않고 여기서 지웁니다.
-- 1. 가족 코스로 신청한 참가 신청은 같은 회차의 풀코스(개인)으로 옮김 (완주 기준이 같음)
-- 2. 신청이 남아 있지 않은 가족 코스만 삭제. 옮기지 못한 신청이 있으면 그 코스는 남김
-- courses.is_family 칸은 응답 형식 유지를 위해 그대로 둡니다.

UPDATE enrollments e
SET course_id  = p.id,
    updated_at = now()
FROM courses f
JOIN courses p
  ON p.round_id = f.round_id
 AND p.name = '풀코스(개인)'
 AND p.is_family = FALSE
WHERE e.course_id = f.id
  AND f.is_family = TRUE;

DELETE FROM courses f
WHERE f.is_family = TRUE
  AND NOT EXISTS (SELECT 1 FROM enrollments e WHERE e.course_id = f.id);
