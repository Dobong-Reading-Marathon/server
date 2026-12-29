-- V29: 질문 파트 6개로 통일 (예전 값을 새 값으로 변경)

-- 독서 기록, 독서달력 -> 기록
UPDATE inquiries SET category = 'RECORD' WHERE category IN ('READING_LOG', 'CALENDAR');
UPDATE faqs SET category = 'RECORD' WHERE category IN ('READING_LOG', 'CALENDAR');

-- 개인정보 변경 -> 계정
UPDATE inquiries SET category = 'ACCOUNT' WHERE category = 'PROFILE';
UPDATE faqs SET category = 'ACCOUNT' WHERE category = 'PROFILE';