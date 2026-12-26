-- V26: 등록번호 입력 방식 저장 (F-0301)
--
-- enrollment_books.registration_input_type: 도서 등록 때 등록번호를 넣은 방식
-- - PHOTO: 촬영으로 입력 (카메라로 번호를 읽어 자동 입력)
-- - MANUAL: 직접 입력 (키보드로 입력)
-- - null이면 이 컬럼이 생기기 전에 등록했거나, 입력 방식을 보내지 않은 책
-- - 사진 파일은 저장하지 않음

ALTER TABLE enrollment_books ADD COLUMN registration_input_type VARCHAR(10);