package com.dobong.dobong.admin.submission;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * 접수함(F-0901)에 어떤 상태의 기록이 들어가는지 실제 DB에서 확인한다.
 * 테스트마다 데이터를 넣고, 끝나면 되돌린다 (@Transactional). 실행 전에 로컬 DB가 켜져 있어야 한다.
 */
@SpringBootTest
@Transactional
class AdminSubmissionRepositoryTest {

	@Autowired
	private AdminSubmissionRepository repository;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Test
	@DisplayName("작성중(DRAFT)과 저장(SAVED) 기록은 접수함에 나오지 않는다")
	void excludesDraftAndSaved() {
		// 다른 테스트나 시연용 데이터와 겹치지 않는 연도
		long roundId = insert("INSERT INTO rounds (round_no, year, start_date, end_date) VALUES (1, 2993, '2027-01-05', '2027-11-30') RETURNING id");
		long courseId = insert("INSERT INTO courses (round_id, name, target_pages, target_reviews, target_books) VALUES (?, '시험코스', 500, 1, 3) RETURNING id", roundId);
		long userId = insert("INSERT INTO users (name, phone, login_id, password_hash, privacy_agreed_at, privacy_agreed_version) VALUES ('접수함시험', '01070000401', 't01070000401', 'x', now(), 1) RETURNING id");
		long enrollmentId = insert("INSERT INTO enrollments (user_id, round_id, course_id) VALUES (?, ?, ?) RETURNING id", userId, roundId, courseId);
		long bookId = insert("INSERT INTO books (title, author, total_pages) VALUES ('접수함 시험 책', '저자', 300) RETURNING id");
		long enrollmentBookId = insert("INSERT INTO enrollment_books (enrollment_id, book_id, is_library_owned) VALUES (?, ?, true) RETURNING id", enrollmentId, bookId);

		long draft = addLog(enrollmentBookId, "DRAFT");
		long saved = addLog(enrollmentBookId, "SAVED");
		long submitted = addLog(enrollmentBookId, "SUBMITTED");
		long approved = addLog(enrollmentBookId, "APPROVED");
		long revision = addLog(enrollmentBookId, "REVISION_REQUESTED");

		List<Long> ids = repository.search(null, "%접수함시험%", null).stream()
				.map(AdminSubmissionRepository.Row::getId)
				.toList();

		assertThat(ids).containsExactlyInAnyOrder(submitted, approved, revision);
		assertThat(ids).doesNotContain(draft, saved);
	}

	@Test
	@DisplayName("상세 조회는 서평 본문과 글자 수를 주고, 작성중·저장 기록은 돌려주지 않는다")
	void detailHasReviewAndLength() {
		long roundId = insert("INSERT INTO rounds (round_no, year, start_date, end_date) VALUES (1, 2992, '2027-01-05', '2027-11-30') RETURNING id");
		long courseId = insert("INSERT INTO courses (round_id, name, target_pages, target_reviews, target_books) VALUES (?, '시험코스', 500, 1, 3) RETURNING id", roundId);
		long userId = insert("INSERT INTO users (name, phone, login_id, password_hash, privacy_agreed_at, privacy_agreed_version) VALUES ('상세시험', '01070000402', 't01070000402', 'x', now(), 1) RETURNING id");
		long enrollmentId = insert("INSERT INTO enrollments (user_id, round_id, course_id) VALUES (?, ?, ?) RETURNING id", userId, roundId, courseId);
		long bookId = insert("INSERT INTO books (title, author, total_pages) VALUES ('상세 시험 책', '시험 저자', 300) RETURNING id");
		long enrollmentBookId = insert("INSERT INTO enrollment_books (enrollment_id, book_id, is_library_owned) VALUES (?, ?, true) RETURNING id", enrollmentId, bookId);

		// 한글 3자 + 이모지 1자 = 4자 (DB의 char_length 기준. 이모지를 2자로 세지 않는다)
		String review = "좋은책📚";
		long submitted = insert("INSERT INTO reading_logs (enrollment_book_id, start_page, end_page, read_date, status, quote, review) VALUES (?, 1, 10, '2027-03-01', 'SUBMITTED', '글귀', ?) RETURNING id",
				enrollmentBookId, review);
		long saved = addLog(enrollmentBookId, "SAVED");

		AdminSubmissionRepository.DetailRow detail = repository.findDetail(submitted).orElseThrow();
		assertThat(detail.getEnrollmentId()).isEqualTo(enrollmentId);
		assertThat(detail.getAuthor()).isEqualTo("시험 저자");
		assertThat(detail.getQuote()).isEqualTo("글귀");
		assertThat(detail.getReview()).isEqualTo(review);
		assertThat(detail.getReviewLength()).isEqualTo(4);
		assertThat(repository.findDetail(saved)).isEmpty();

		AdminSubmissionRepository.Row row = repository.search(null, "%상세시험%", null).get(0);
		assertThat(row.getReview()).isEqualTo(review);
		assertThat(row.getReviewLength()).isEqualTo(4);
	}

	@Test
	@DisplayName("회차를 주면 그 회차 참가의 기록만, 심사 대기 건수도 그 회차만 센다 (F-0806)")
	void filtersByRound() {
		long userId = insert("INSERT INTO users (name, phone, login_id, password_hash, privacy_agreed_at, privacy_agreed_version) VALUES ('회차구분시험', '01070000403', 't01070000403', 'x', now(), 1) RETURNING id");
		long bookId = insert("INSERT INTO books (title, author, total_pages) VALUES ('회차 시험 책', '저자', 300) RETURNING id");
		long oldRound = insert("INSERT INTO rounds (round_no, year, start_date, end_date) VALUES (1, 2990, '2026-01-05', '2026-11-30') RETURNING id");
		long newRound = insert("INSERT INTO rounds (round_no, year, start_date, end_date) VALUES (1, 2991, '2027-01-05', '2027-11-30') RETURNING id");
		long oldBook = enrollBook(userId, oldRound, bookId);
		long newBook = enrollBook(userId, newRound, bookId);

		long oldSubmitted = addLog(oldBook, "SUBMITTED");
		long newSubmitted = addLog(newBook, "SUBMITTED");
		long newApproved = addLog(newBook, "APPROVED");
		long pendingAll = repository.countPending(null);

		List<Long> ids = repository.search(null, "%회차구분시험%", newRound).stream()
				.map(AdminSubmissionRepository.Row::getId)
				.toList();
		assertThat(ids).containsExactlyInAnyOrder(newSubmitted, newApproved).doesNotContain(oldSubmitted);
		assertThat(repository.search(null, "%회차구분시험%", null)).hasSize(3);
		assertThat(repository.countPending(newRound)).isEqualTo(1);
		assertThat(repository.countPending(oldRound)).isEqualTo(1);
		assertThat(pendingAll).isGreaterThanOrEqualTo(2);
		assertThat(repository.search(null, "%회차구분시험%", 999_999_999L)).isEmpty();
	}

	@Test
	@DisplayName("제출 시각·심사 시각이 있는 기록도 목록·상세에서 읽힌다 (timestamptz는 Instant)")
	void readsTimestamps() {
		long userId = insert("INSERT INTO users (name, phone, login_id, password_hash, privacy_agreed_at, privacy_agreed_version) VALUES ('시각시험', '01070000404', 't01070000404', 'x', now(), 1) RETURNING id");
		long bookId = insert("INSERT INTO books (title, author, total_pages) VALUES ('시각 시험 책', '저자', 300) RETURNING id");
		long roundId = insert("INSERT INTO rounds (round_no, year, start_date, end_date) VALUES (1, 2989, '2027-01-05', '2027-11-30') RETURNING id");
		long enrollmentBookId = enrollBook(userId, roundId, bookId);
		long id = insert("INSERT INTO reading_logs (enrollment_book_id, start_page, end_page, read_date, status, submitted_at, reviewed_at) VALUES (?, 1, 10, '2027-03-01', 'APPROVED', '2027-03-02 01:00:00+00', '2027-03-03 01:00:00+00') RETURNING id",
				enrollmentBookId);

		AdminSubmissionRepository.Row row = repository.search(null, "%시각시험%", roundId).get(0);
		assertThat(row.getSubmittedAt()).isEqualTo(java.time.Instant.parse("2027-03-02T01:00:00Z"));
		AdminSubmissionRepository.DetailRow detail = repository.findDetail(id).orElseThrow();
		assertThat(detail.getReviewedAt()).isEqualTo(java.time.Instant.parse("2027-03-03T01:00:00Z"));
		assertThat(AdminSubmissionService.toKst(row.getSubmittedAt()).toString()).isEqualTo("2027-03-02T10:00+09:00");
	}

	private long enrollBook(long userId, long roundId, long bookId) {
		long courseId = insert("INSERT INTO courses (round_id, name, target_pages, target_reviews, target_books) VALUES (?, '시험코스', 500, 1, 3) RETURNING id", roundId);
		long enrollmentId = insert("INSERT INTO enrollments (user_id, round_id, course_id) VALUES (?, ?, ?) RETURNING id", userId, roundId, courseId);
		return insert("INSERT INTO enrollment_books (enrollment_id, book_id, is_library_owned) VALUES (?, ?, true) RETURNING id", enrollmentId, bookId);
	}

	private long addLog(long enrollmentBookId, String status) {
		return insert("INSERT INTO reading_logs (enrollment_book_id, start_page, end_page, read_date, status) VALUES (?, 1, 10, '2027-03-01', ?) RETURNING id",
				enrollmentBookId, status);
	}

	private long insert(String sql, Object... args) {
		return jdbcTemplate.queryForObject(sql, Long.class, args);
	}
}
