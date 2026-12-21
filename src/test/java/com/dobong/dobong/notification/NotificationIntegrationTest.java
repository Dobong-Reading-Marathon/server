package com.dobong.dobong.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.dobong.dobong.admin.submission.AdminSubmissionService;
import com.dobong.dobong.admin.submission.AdminSubmissionService.Result;
import com.dobong.dobong.common.ApiException;
import com.dobong.dobong.notification.dto.NotificationListResponse;
import com.dobong.dobong.user.UserPurgeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * 심사 결과 알림(F-0407)을 실제 DB에서 확인한다.
 * 테스트마다 데이터를 넣고, 끝나면 되돌린다 (@Transactional). 실행 전에 로컬 DB가 켜져 있어야 한다.
 */
@SpringBootTest
@Transactional
class NotificationIntegrationTest {

	@Autowired
	private AdminSubmissionService adminSubmissionService;

	@Autowired
	private NotificationService notificationService;

	@Autowired
	private UserPurgeRepository userPurgeRepository;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	private long adminId;
	private long userId;
	private long enrollmentBookId;

	@BeforeEach
	void setUp() {
		// 다른 테스트나 시연용 데이터와 겹치지 않는 연도·전화번호
		adminId = insert("INSERT INTO admins (login_id, password_hash, name) VALUES ('notiadmin', 'x', '알림관리자') RETURNING id");
		long roundId = insert("INSERT INTO rounds (round_no, year, start_date, end_date) VALUES (1, 2981, '2027-01-05', '2027-11-30') RETURNING id");
		long courseId = insert("INSERT INTO courses (round_id, name, target_pages, target_reviews, target_books) VALUES (?, '시험코스', 500, 1, 3) RETURNING id", roundId);
		userId = addUser("알림시험", "01070000501");
		long enrollmentId = insert("INSERT INTO enrollments (user_id, round_id, course_id) VALUES (?, ?, ?) RETURNING id", userId, roundId, courseId);
		long bookId = insert("INSERT INTO books (title, author, total_pages) VALUES ('알림 시험 책', '저자', 300) RETURNING id");
		enrollmentBookId = insert("INSERT INTO enrollment_books (enrollment_id, book_id, is_library_owned) VALUES (?, ?, true) RETURNING id", enrollmentId, bookId);
	}

	@Test
	@DisplayName("승인하면 기록 주인에게 승인 알림이 1건 생기고, 안 읽은 개수는 1")
	void approveCreatesNotification() {
		long logId = addLog("SUBMITTED");

		assertThat(adminSubmissionService.approve(logId, adminId)).isEqualTo(Result.OK);

		NotificationListResponse response = notificationService.getMyNotifications(userId);
		assertThat(response.unreadCount()).isEqualTo(1);
		assertThat(response.notifications()).hasSize(1);
		NotificationListResponse.Item item = response.notifications().get(0);
		assertThat(item.readingLogId()).isEqualTo(logId);
		assertThat(item.type()).isEqualTo(NotificationType.APPROVED);
		assertThat(item.read()).isFalse();
	}

	@Test
	@DisplayName("보완요청하면 기록 주인에게 보완요청 알림이 1건 생긴다")
	void revisionCreatesNotification() {
		long logId = addLog("SUBMITTED");

		assertThat(adminSubmissionService.requestRevision(logId, adminId, "분량을 채워 주세요")).isEqualTo(Result.OK);

		NotificationListResponse response = notificationService.getMyNotifications(userId);
		assertThat(response.notifications()).hasSize(1);
		assertThat(response.notifications().get(0).type()).isEqualTo(NotificationType.REVISION_REQUESTED);
	}

	@Test
	@DisplayName("심사 대기가 아닌 기록은 승인·보완요청이 안 되고(409), 알림도 생기지 않는다")
	void invalidStateCreatesNoNotification() {
		long savedId = addLog("SAVED");

		assertThat(adminSubmissionService.approve(savedId, adminId)).isEqualTo(Result.INVALID_STATE);
		assertThat(adminSubmissionService.requestRevision(savedId, adminId, "사유")).isEqualTo(Result.INVALID_STATE);

		assertThat(countNotifications(userId)).isZero();
	}

	@Test
	@DisplayName("목록은 최신순이고, 읽음 처리하면 안 읽은 개수가 줄어든다")
	void listIsNewestFirstAndMarkAsRead() {
		long logId = addLog("SUBMITTED");
		long older = addNotification(userId, logId, "2027-03-01T10:00:00Z");
		long newer = addNotification(userId, logId, "2027-03-02T10:00:00Z");

		NotificationListResponse before = notificationService.getMyNotifications(userId);
		assertThat(before.notifications()).extracting(NotificationListResponse.Item::id).containsExactly(newer, older);
		assertThat(before.unreadCount()).isEqualTo(2);

		notificationService.markAsRead(userId, newer);

		NotificationListResponse after = notificationService.getMyNotifications(userId);
		assertThat(after.unreadCount()).isEqualTo(1);
		assertThat(after.notifications().get(0).read()).isTrue();
	}

	@Test
	@DisplayName("남의 알림을 읽음 처리하면 404이고, 그 알림은 그대로 안 읽음")
	void cannotMarkOthersNotification() {
		long logId = addLog("SUBMITTED");
		long notificationId = addNotification(userId, logId, "2027-03-01T10:00:00Z");
		long otherUserId = addUser("다른사람", "01070000502");

		assertThatThrownBy(() -> notificationService.markAsRead(otherUserId, notificationId))
				.isInstanceOf(ApiException.class)
				.extracting(e -> ((ApiException) e).getStatus())
				.isEqualTo(HttpStatus.NOT_FOUND);

		assertThat(notificationService.getMyNotifications(userId).unreadCount()).isEqualTo(1);
	}

	@Test
	@DisplayName("알림이 있는 회원도 탈퇴 파기가 되고, 알림도 함께 지워진다")
	void purgeDeletesNotifications() {
		long logId = addLog("SUBMITTED");
		adminSubmissionService.approve(logId, adminId);
		assertThat(countNotifications(userId)).isEqualTo(1);

		userPurgeRepository.purge(userId);

		assertThat(countNotifications(userId)).isZero();
		assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM users WHERE id = ?", Long.class, userId)).isZero();
	}

	private long addUser(String name, String phone) {
		return insert("INSERT INTO users (name, phone, login_id, password_hash, privacy_agreed_at, privacy_agreed_version) VALUES (?, ?, ?, 'x', now(), 1) RETURNING id",
				name, phone, "t" + phone);
	}

	private long addLog(String status) {
		return insert("INSERT INTO reading_logs (enrollment_book_id, start_page, end_page, read_date, status) VALUES (?, 1, 10, '2027-03-01', ?) RETURNING id",
				enrollmentBookId, status);
	}

	// 만든 시각을 정해서 넣는다 (최신순 정렬 확인용)
	private long addNotification(long ownerId, long readingLogId, String createdAt) {
		return insert("INSERT INTO notifications (user_id, reading_log_id, type, message, created_at) VALUES (?, ?, 'APPROVED', '시험 알림', CAST(? AS timestamptz)) RETURNING id",
				ownerId, readingLogId, createdAt);
	}

	private long countNotifications(long ownerId) {
		return jdbcTemplate.queryForObject("SELECT count(*) FROM notifications WHERE user_id = ?", Long.class, ownerId);
	}

	private long insert(String sql, Object... args) {
		return jdbcTemplate.queryForObject(sql, Long.class, args);
	}
}