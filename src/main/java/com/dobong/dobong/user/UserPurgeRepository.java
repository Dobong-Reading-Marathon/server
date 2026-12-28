package com.dobong.dobong.user;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 탈퇴 회원의 데이터 파기 (이슈 10)
 *
 * - 참조 순서대로 지움: 알림 → 질문 → 독서기록 → 등록 도서 → 코스 변경 이력 → 참가 신청 → 로그인 세션 → 회원
 * - 지우기 전에 회원·참가·등록 도서 행을 잠가, 지우는 동안 새 기록이 붙지 않게 함
 * - 호출하는 쪽의 트랜잭션 안에서 실행
 * - 회원과 연결된 테이블이 새로 생기면 여기에 꼭 추가 (가족 풀코스 등)
 */
@Repository
@RequiredArgsConstructor
public class UserPurgeRepository {

	private final JdbcTemplate jdbc;

	public record PurgeResult(int enrollments, int readingLogs) {
	}

	public PurgeResult purge(long userId) {
		lock(userId);

		// 알림은 독서기록과 회원을 참조하므로 가장 먼저 지움 (F-0407)
		jdbc.update("DELETE FROM notifications WHERE user_id = ?", userId);

		// 질문은 회원을 참조하므로 회원보다 먼저 지움
		jdbc.update("DELETE FROM inquiries WHERE user_id = ?", userId);

		int readingLogs = jdbc.update("""
				DELETE FROM reading_logs WHERE enrollment_book_id IN (
				    SELECT eb.id FROM enrollment_books eb JOIN enrollments e ON e.id = eb.enrollment_id
				    WHERE e.user_id = ?)""", userId);
		jdbc.update("""
				DELETE FROM enrollment_books WHERE enrollment_id IN (SELECT id FROM enrollments WHERE user_id = ?)""",
				userId);
		jdbc.update("""
				DELETE FROM enrollment_course_changes WHERE enrollment_id IN (SELECT id FROM enrollments WHERE user_id = ?)""",
				userId);
		int enrollments = jdbc.update("DELETE FROM enrollments WHERE user_id = ?", userId);
		jdbc.update("DELETE FROM auth_sessions WHERE user_id = ?", userId);
		jdbc.update("DELETE FROM users WHERE id = ?", userId);
		return new PurgeResult(enrollments, readingLogs);
	}

	public void recordWithdrawal(long userId, String method, Long adminId, PurgeResult result) {
		jdbc.update("""
				INSERT INTO user_withdrawals (user_id, method, admin_id, enrollment_count, reading_log_count)
				VALUES (?, ?, ?, ?, ?)""", userId, method, adminId, result.enrollments(), result.readingLogs());
	}

	private void lock(long userId) {
		jdbc.queryForList("SELECT id FROM users WHERE id = ? FOR UPDATE", Long.class, userId);
		List<Long> enrollmentIds = jdbc.queryForList(
				"SELECT id FROM enrollments WHERE user_id = ? FOR UPDATE", Long.class, userId);
		if (!enrollmentIds.isEmpty()) {
			jdbc.queryForList("""
					SELECT eb.id FROM enrollment_books eb JOIN enrollments e ON e.id = eb.enrollment_id
					WHERE e.user_id = ? FOR UPDATE OF eb""", Long.class, userId);
		}
	}
}