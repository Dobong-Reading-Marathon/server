package com.dobong.dobong.participant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.dobong.dobong.common.ApiException;
import com.dobong.dobong.notification.NotificationService;
import com.dobong.dobong.notification.NotificationType;
import com.dobong.dobong.notification.dto.NotificationListResponse;
import com.dobong.dobong.participant.dto.CompletionApprovalRequest;
import com.dobong.dobong.participant.dto.CompletionApprovalResponse;
import com.dobong.dobong.participant.dto.EnrollmentDetailResponse;
import com.dobong.dobong.participant.dto.VerifiedLoanCountResponse;
import com.dobong.dobong.participant.dto.VerifiedPagesResponse;
import com.dobong.dobong.progress.CompletionService;
import com.dobong.dobong.progress.CompletionStatus;
import java.time.LocalDate;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

/**
 * 완주 승인(F-0803)의 조건, 인증서 번호, 저장 값을 실제 DB에서 확인한다.
 * 테스트마다 데이터를 넣고, 끝나면 되돌린다 (@Transactional). 실행 전에 로컬 DB가 켜져 있어야 한다.
 */
@SpringBootTest
@Transactional
class CompletionApprovalServiceTest {

	private static final LocalDate IN_PERIOD = LocalDate.of(2027, 3, 1);
	private static final String REVIEW_500 = "가".repeat(500);

	@Autowired
	private CompletionApprovalService service;

	@Autowired
	private ParticipantService participantService;

	@Autowired
	private VerifiedLoanService verifiedLoanService;

	@Autowired
	private VerifiedPagesService verifiedPagesService;

	@Autowired
	private CompletionService completionService;

	@Autowired
	private NotificationService notificationService;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	private long roundId;
	private long courseId; // 500쪽, 서평 1편, 대출 3권
	private long adminId;

	@BeforeEach
	void setUp() {
		// 다른 테스트나 시연용 데이터와 겹치지 않는 연도
		roundId = insert("INSERT INTO rounds (round_no, year, start_date, end_date) VALUES (1, 2992, '2027-01-05', '2027-11-30') RETURNING id");
		courseId = insert("INSERT INTO courses (round_id, name, target_pages, target_reviews, target_books) VALUES (?, '시험코스', 500, 1, 3) RETURNING id", roundId);
		adminId = insert("INSERT INTO admins (login_id, password_hash, name) VALUES ('completion-test-admin', ?, '사서') RETURNING id",
				new BCryptPasswordEncoder().encode("admin-pass-2027"));
	}

	@Test
	@DisplayName("기준을 채운 참가자를 승인하면 완주가 되고, 회차별 인증서 번호가 차례로 붙는다")
	void approve() {
		long first = pendingParticipant("01070000301");
		long second = pendingParticipant("01070000302");

		CompletionApprovalResponse response = service.approve(first, adminId, new CompletionApprovalRequest(3, null));

		assertThat(response.status()).isEqualTo(CompletionStatus.COMPLETED);
		assertThat(response.certificateNo()).isEqualTo("DB-2992-1-0001");
		assertThat(response.approvalNote()).isNull();
		assertThat(service.approve(second, adminId, new CompletionApprovalRequest(5, "  ")).certificateNo())
				.isEqualTo("DB-2992-1-0002");

		Map<String, Object> saved = jdbcTemplate.queryForMap(
				"SELECT status, verified_loan_count, approved_by, approved_at, certificate_no FROM enrollments WHERE id = ?", first);
		assertThat(saved.get("status")).isEqualTo("COMPLETED");
		assertThat(saved.get("verified_loan_count")).isEqualTo(3);
		assertThat(saved.get("approved_by")).isEqualTo(adminId);
		assertThat(saved.get("approved_at")).isNotNull();
		// 승인 때 확인한 값과 그때의 예상 대출 권수(등록한 책 1권), 확인 시각을 남긴다
		Map<String, Object> loan = jdbcTemplate.queryForMap(
				"SELECT verified_loan_expected, verified_loan_at FROM enrollments WHERE id = ?", first);
		assertThat(loan.get("verified_loan_expected")).isEqualTo(1);
		assertThat(loan.get("verified_loan_at")).isNotNull();

		// 사용자별 기록 조회에도 승인 정보가 보인다
		EnrollmentDetailResponse detail = participantService.getDetail(first);
		assertThat(detail.status()).isEqualTo(CompletionStatus.COMPLETED);
		assertThat(detail.certificateNo()).isEqualTo("DB-2992-1-0001");
		assertThat(detail.verifiedLoanCount()).isEqualTo(3);
	}

	@Test
	@DisplayName("완주를 승인하면 그 참가자에게만 알림이 1건 생기고, 승인에 실패하면 생기지 않는다")
	void approveCreatesNotification() {
		long approved = pendingParticipant("01070000391");
		long other = pendingParticipant("01070000392");

		service.approve(approved, adminId, new CompletionApprovalRequest(3, null));
		assertError(() -> service.approve(approved, adminId, new CompletionApprovalRequest(3, null)),
				HttpStatus.CONFLICT, "ALREADY_COMPLETED");
		assertError(() -> service.approve(other, adminId, new CompletionApprovalRequest(2, null)),
				HttpStatus.CONFLICT, "COMPLETION_NOT_MET");

		NotificationListResponse response = notificationService.getMyNotifications(userIdOf(approved));
		assertThat(response.unreadCount()).isEqualTo(1);
		assertThat(response.notifications()).hasSize(1);
		NotificationListResponse.Item item = response.notifications().get(0);
		assertThat(item.type()).isEqualTo(NotificationType.COMPLETION_APPROVED);
		assertThat(item.readingLogId()).isNull();
		assertThat(item.message()).contains("DB-2992-1-0001");
		assertThat(notificationService.getMyNotifications(userIdOf(other)).notifications()).isEmpty();
	}

	private long userIdOf(long enrollmentId) {
		return jdbcTemplate.queryForObject("SELECT user_id FROM enrollments WHERE id = ?", Long.class, enrollmentId);
	}

	@Test
	@DisplayName("이미 완주한 참가자는 다시 승인할 수 없다 (409)")
	void alreadyCompleted() {
		long enrollment = pendingParticipant("01070000303");
		service.approve(enrollment, adminId, new CompletionApprovalRequest(3, null));

		assertError(() -> service.approve(enrollment, adminId, new CompletionApprovalRequest(3, null)),
				HttpStatus.CONFLICT, "ALREADY_COMPLETED");
	}

	@Test
	@DisplayName("쪽수·서평 기준이나 대출 권수가 모자라면 사유 없이는 승인할 수 없다 (409)")
	void criteriaNotMet() {
		long shortPages = enroll("01070000304");
		addLog(addBook(shortPages, 300), 1, 300, REVIEW_500, "APPROVED"); // 300 / 500쪽
		long pending = pendingParticipant("01070000305");

		assertError(() -> service.approve(shortPages, adminId, new CompletionApprovalRequest(3, null)),
				HttpStatus.CONFLICT, "COMPLETION_NOT_MET");
		// 쪽수, 서평은 채웠지만 대출 권수 2 < 3
		assertError(() -> service.approve(pending, adminId, new CompletionApprovalRequest(2, null)),
				HttpStatus.CONFLICT, "COMPLETION_NOT_MET");
	}

	@Test
	@DisplayName("기준을 못 채워도 사유를 적으면 승인하고 사유를 남긴다")
	void approveWithNote() {
		long enrollment = enroll("01070000306"); // 기록 없음

		CompletionApprovalResponse response = service.approve(enrollment, adminId,
				new CompletionApprovalRequest(10, " 오프라인 수첩 합산 "));

		assertThat(response.status()).isEqualTo(CompletionStatus.COMPLETED);
		assertThat(response.approvalNote()).isEqualTo("오프라인 수첩 합산");
		assertThat(jdbcTemplate.queryForObject("SELECT approval_note FROM enrollments WHERE id = ?", String.class, enrollment))
				.isEqualTo("오프라인 수첩 합산");
	}

	@Test
	@DisplayName("승인 전에 대출 권수를 저장하면 판정에 바로 쓰고, 그 뒤 등록한 책도 더한다")
	void saveVerifiedLoanCount() {
		long enrollment = pendingParticipant("01070000307"); // 500쪽, 서평 1편, 등록한 책 1권 < 3권
		assertThat(participantService.getDetail(enrollment).status()).isEqualTo(CompletionStatus.IN_PROGRESS);

		VerifiedLoanCountResponse saved = verifiedLoanService.save(enrollment, 3);
		assertThat(saved.status()).isEqualTo(CompletionStatus.PENDING_APPROVAL);
		assertThat(saved.loan().expected()).isEqualTo(1);
		assertThat(saved.loan().verifiedCount()).isEqualTo(3);
		assertThat(saved.loan().verifiedExpected()).isEqualTo(1);
		assertThat(saved.loan().verifiedAt()).isNotNull();
		assertThat(saved.loan().judged()).isEqualTo(3);

		// 확인 뒤 1권 더 등록 → 3 + 1
		addBook(enrollment, 100);
		EnrollmentDetailResponse detail = participantService.getDetail(enrollment);
		assertThat(detail.verifiedLoanCount()).isEqualTo(3);
		assertThat(detail.loan().booksAddedSinceVerified()).isEqualTo(1);
		assertThat(detail.loan().judged()).isEqualTo(4);
		assertThat(detail.progress().books().current()).isEqualTo(4);

		// 고치면 그 시점의 예상 값으로 다시 남긴다
		VerifiedLoanCountResponse edited = verifiedLoanService.save(enrollment, 2);
		assertThat(edited.loan().verifiedExpected()).isEqualTo(2);
		assertThat(edited.loan().judged()).isEqualTo(2);
		assertThat(edited.status()).isEqualTo(CompletionStatus.IN_PROGRESS);

		// 지우면 예상 대출 권수(등록한 책 2권)로 돌아간다
		VerifiedLoanCountResponse cleared = verifiedLoanService.save(enrollment, null);
		assertThat(cleared.loan().verifiedCount()).isNull();
		assertThat(cleared.loan().verifiedAt()).isNull();
		assertThat(cleared.loan().judged()).isEqualTo(2);
	}

	@Test
	@DisplayName("서평과 대출 권수를 채우고 쪽수만 모자라면 완주 승인 예정자로 보이고, 상태로 거를 수 있다")
	void approvalExpected() {
		long enrollment = enroll("01070000308");
		addLog(addBook(enrollment, 300), 1, 300, REVIEW_500, "APPROVED"); // 300 / 500쪽
		verifiedLoanService.save(enrollment, 5);

		assertThat(participantService.getDetail(enrollment).status()).isEqualTo(CompletionStatus.APPROVAL_EXPECTED);
		assertThat(participantService.findAll(roundId, new ParticipantFilter(null, null, CompletionStatus.APPROVAL_EXPECTED)))
				.extracting(p -> p.row().target().enrollmentId()).containsExactly(enrollment);
	}

	@Test
	@DisplayName("완주 승인한 참가자의 대출 권수는 고칠 수 없고 (409), 없는 참가 신청은 404")
	void saveVerifiedLoanCountErrors() {
		long enrollment = pendingParticipant("01070000309");
		service.approve(enrollment, adminId, new CompletionApprovalRequest(3, null));

		assertError(() -> verifiedLoanService.save(enrollment, 10), HttpStatus.CONFLICT, "ALREADY_COMPLETED");
		assertError(() -> verifiedLoanService.save(Long.MAX_VALUE, 3), HttpStatus.NOT_FOUND, "ENROLLMENT_NOT_FOUND");
	}

	@Test
	@DisplayName("쪽수를 확인하면 관리자 목록·상세의 쪽수와 판정에 반영하고, 그 뒤에 쓴 기록도 더한다")
	void saveVerifiedPages() {
		long enrollment = enroll("01070000310");
		addLog(addBook(enrollment, 300), 1, 300, REVIEW_500, "APPROVED"); // 300 / 500쪽
		verifiedLoanService.save(enrollment, 3);
		assertThat(participantService.getDetail(enrollment).pages().verifiedPages()).isNull();
		assertThat(participantService.getDetail(enrollment).status()).isEqualTo(CompletionStatus.APPROVAL_EXPECTED);

		VerifiedPagesResponse saved = verifiedPagesService.save(enrollment, 500);
		assertThat(saved.status()).isEqualTo(CompletionStatus.PENDING_APPROVAL);
		assertThat(saved.pages().expected()).isEqualTo(300);
		assertThat(saved.pages().verifiedPages()).isEqualTo(500);
		assertThat(saved.pages().verifiedExpected()).isEqualTo(300);
		assertThat(saved.pages().verifiedAt()).isNotNull();
		assertThat(saved.pages().judged()).isEqualTo(500);

		// 확인 뒤 50쪽 더 기록 → 500 + 50. 책별 쪽수는 기록 그대로
		addLog(addBook(enrollment, 100), 1, 50, null, "SAVED");
		EnrollmentDetailResponse detail = participantService.getDetail(enrollment);
		assertThat(detail.pages().pagesAddedSinceVerified()).isEqualTo(50);
		assertThat(detail.pages().judged()).isEqualTo(550);
		assertThat(detail.progress().pages().current()).isEqualTo(550);
		assertThat(detail.books()).extracting(EnrollmentDetailResponse.BookDetail::readPages).containsExactly(300, 50);
		assertThat(participantService.findAll(roundId, new ParticipantFilter(null, null, CompletionStatus.PENDING_APPROVAL)))
				.singleElement().satisfies(p -> assertThat(p.completion().pages().current()).isEqualTo(550));

		// 고치면 그 시점의 기록으로 다시 남긴다. 기록보다 적게도 고칠 수 있다
		VerifiedPagesResponse edited = verifiedPagesService.save(enrollment, 100);
		assertThat(edited.pages().verifiedExpected()).isEqualTo(350);
		assertThat(edited.pages().judged()).isEqualTo(100);
		assertThat(edited.status()).isEqualTo(CompletionStatus.APPROVAL_EXPECTED);

		// 지우면 앱에 기록한 쪽수로 돌아간다
		VerifiedPagesResponse cleared = verifiedPagesService.save(enrollment, null);
		assertThat(cleared.pages().verifiedPages()).isNull();
		assertThat(cleared.pages().verifiedAt()).isNull();
		assertThat(cleared.pages().judged()).isEqualTo(350);
	}

	@Test
	@DisplayName("확인한 쪽수는 참가자 본인의 진행 현황에 반영하지 않는다")
	void verifiedPagesHiddenFromParticipant() {
		long enrollment = enroll("01070000311");
		addLog(addBook(enrollment, 300), 1, 300, REVIEW_500, "APPROVED");
		verifiedPagesService.save(enrollment, 500);

		long userId = jdbcTemplate.queryForObject("SELECT user_id FROM enrollments WHERE id = ?", Long.class, enrollment);
		assertThat(completionService.getMyProgress(userId, enrollment).pages().current()).isEqualTo(300);
	}

	@Test
	@DisplayName("확인한 쪽수로 기준을 채우면 사유 없이 승인할 수 있고, 승인 뒤에는 고칠 수 없다 (409). 없는 참가 신청은 404")
	void approveWithVerifiedPages() {
		long enrollment = enroll("01070000312");
		addLog(addBook(enrollment, 300), 1, 300, REVIEW_500, "APPROVED");
		verifiedPagesService.save(enrollment, 500);

		assertThat(service.approve(enrollment, adminId, new CompletionApprovalRequest(3, null)).status())
				.isEqualTo(CompletionStatus.COMPLETED);
		assertError(() -> verifiedPagesService.save(enrollment, 600), HttpStatus.CONFLICT, "ALREADY_COMPLETED");
		assertError(() -> verifiedPagesService.save(Long.MAX_VALUE, 600), HttpStatus.NOT_FOUND, "ENROLLMENT_NOT_FOUND");
	}

	@Test
	@DisplayName("없는 참가 신청은 404")
	void notFound() {
		assertError(() -> service.approve(Long.MAX_VALUE, adminId, new CompletionApprovalRequest(3, null)),
				HttpStatus.NOT_FOUND, "ENROLLMENT_NOT_FOUND");
	}

	/** 500쪽, 승인된 500자 서평 1편을 채운 참가자 (완주 승인 대기) */
	private long pendingParticipant(String phone) {
		long enrollment = enroll(phone);
		addLog(addBook(enrollment, 500), 1, 500, REVIEW_500, "APPROVED");
		return enrollment;
	}

	private long enroll(String phone) {
		long userId = insert("INSERT INTO users (name, phone, login_id, password_hash, privacy_agreed_at, privacy_agreed_version) VALUES ('테스트', ?, 't' || ?, 'x', now(), 1) RETURNING id", phone, phone);
		return insert("INSERT INTO enrollments (user_id, round_id, course_id) VALUES (?, ?, ?) RETURNING id", userId, roundId, courseId);
	}

	private long addBook(long enrollmentId, int totalPages) {
		long bookId = insert("INSERT INTO books (title, author, total_pages) VALUES ('책', '저자', ?) RETURNING id", totalPages);
		return insert("INSERT INTO enrollment_books (enrollment_id, book_id, is_library_owned) VALUES (?, ?, true) RETURNING id",
				enrollmentId, bookId);
	}

	private void addLog(long enrollmentBookId, int start, int end, String review, String status) {
		jdbcTemplate.update("INSERT INTO reading_logs (enrollment_book_id, start_page, end_page, read_date, review, status) VALUES (?, ?, ?, ?, ?, ?)",
				enrollmentBookId, start, end, IN_PERIOD, review, status);
	}

	private static void assertError(Runnable call, HttpStatus status, String code) {
		assertThatThrownBy(call::run).isInstanceOfSatisfying(ApiException.class, e -> {
			assertThat(e.getStatus()).isEqualTo(status);
			assertThat(e.getCode()).isEqualTo(code);
		});
	}

	private long insert(String sql, Object... args) {
		return jdbcTemplate.queryForObject(sql, Long.class, args);
	}
}
