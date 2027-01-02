package com.dobong.dobong.user;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

/**
 * 회원 탈퇴를 HTTP로 확인. 로컬 DB 필요.
 * 가입 → 참가·도서·기록·코스 변경 이력을 SQL로 붙임 → 탈퇴 → 모두 지워졌는지, 파기 기록, 다시 가입되는지 확인
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class UserWithdrawalIntegrationTest {

	private static final String PASSWORD = "reading2027!";
	private static final Pattern TOKEN = Pattern.compile("\"token\"\\s*:\\s*\"([^\"]+)\"");

	@Value("${local.server.port}")
	private int port;

	@Autowired
	private JdbcTemplate jdbc;

	private final HttpClient http = HttpClient.newHttpClient();
	private String phone;
	private String loginId;
	private String adminLoginId;
	private Long bookId;

	@BeforeEach
	void setUp() {
		int n = ThreadLocalRandom.current().nextInt(10_000_000);
		phone = "0105" + String.format("%07d", n);
		loginId = "wd" + String.format("%07d", n);
		adminLoginId = "wdadmin" + n;
	}

	@AfterEach
	void cleanUp() {
		Long userId = userId();
		if (userId != null) {
			jdbc.update("DELETE FROM reading_logs WHERE enrollment_book_id IN (SELECT eb.id FROM enrollment_books eb "
					+ "JOIN enrollments e ON e.id = eb.enrollment_id WHERE e.user_id = ?)", userId);
			jdbc.update("DELETE FROM enrollment_books WHERE enrollment_id IN (SELECT id FROM enrollments WHERE user_id = ?)",
					userId);
			jdbc.update("DELETE FROM enrollment_course_changes WHERE enrollment_id IN "
					+ "(SELECT id FROM enrollments WHERE user_id = ?)", userId);
			jdbc.update("DELETE FROM enrollments WHERE user_id = ?", userId);
			jdbc.update("DELETE FROM users WHERE id = ?", userId);
		}
		if (bookId != null) {
			jdbc.update("DELETE FROM books WHERE id = ?", bookId);
		}
		jdbc.update("DELETE FROM user_withdrawals WHERE admin_id IN (SELECT id FROM admins WHERE login_id = ?)",
				adminLoginId);
		jdbc.update("DELETE FROM admins WHERE login_id = ?", adminLoginId);
	}

	@Test
	@DisplayName("본인 탈퇴: 틀린 비밀번호 400 → 맞으면 204, 참가·도서·기록·세션 파기, 파기 기록, 같은 번호로 다시 가입")
	void withdrawSelf() throws Exception {
		String token = token(signup().body());
		long userId = userId();
		addRecords(userId);

		HttpResponse<String> wrong = withdraw(token, "wrong-pass1!");
		assertThat(wrong.statusCode()).isEqualTo(400);
		assertThat(wrong.body()).contains("WRONG_CURRENT_PASSWORD");
		assertThat(userId()).isEqualTo(userId);

		assertThat(withdraw(token, PASSWORD).statusCode()).isEqualTo(204);

		assertThat(userId()).isNull();
		assertThat(count("SELECT count(*) FROM enrollments WHERE user_id = ?", userId)).isZero();
		assertThat(count("SELECT count(*) FROM auth_sessions WHERE user_id = ?", userId)).isZero();
		assertThat(count("SELECT count(*) FROM enrollment_books WHERE book_id = ?", bookId)).isZero();
		Map<String, Object> record = jdbc.queryForMap(
				"SELECT method, admin_id, enrollment_count, reading_log_count FROM user_withdrawals WHERE user_id = ?",
				userId);
		assertThat(record).containsEntry("method", "SELF").containsEntry("enrollment_count", 1)
				.containsEntry("reading_log_count", 1);
		assertThat(record.get("admin_id")).isNull();
		jdbc.update("DELETE FROM user_withdrawals WHERE user_id = ?", userId);

		// 지운 토큰은 쓸 수 없고, 같은 번호·아이디로 다시 가입 가능
		assertThat(get("/api/users/me", token).statusCode()).isEqualTo(401);
		assertThat(signup().statusCode()).isEqualTo(201);
	}

	@Test
	@DisplayName("관리자 대리 탈퇴: 이름이 다르면 404, 맞으면 204와 처리한 관리자 기록. 참가자 토큰으로는 401")
	void withdrawByAdmin() throws Exception {
		String userToken = token(signup().body());
		long userId = userId();
		addRecords(userId);
		jdbc.update("INSERT INTO admins (login_id, password_hash, name) VALUES (?, ?, '관리자')",
				adminLoginId, new BCryptPasswordEncoder().encode("admin-pass-2027!"));
		long adminId = jdbc.queryForObject("SELECT id FROM admins WHERE login_id = ?", Long.class, adminLoginId);
		String adminToken = token(post("/api/admin/auth/login", null, """
				{"loginId":"%s","password":"admin-pass-2027!"}""".formatted(adminLoginId)).body());

		assertThat(post("/api/admin/user-withdrawals", userToken, body("홍길동")).statusCode()).isEqualTo(401);
		assertThat(post("/api/admin/user-withdrawals", adminToken, body("김철수")).statusCode()).isEqualTo(404);
		assertThat(userId()).isEqualTo(userId);

		assertThat(post("/api/admin/user-withdrawals", adminToken, body("홍길동")).statusCode()).isEqualTo(204);

		assertThat(userId()).isNull();
		Map<String, Object> record = jdbc.queryForMap(
				"SELECT method, admin_id FROM user_withdrawals WHERE user_id = ?", userId);
		assertThat(record).containsEntry("method", "ADMIN").containsEntry("admin_id", adminId);
		assertThat(get("/api/users/me", userToken).statusCode()).isEqualTo(401);
	}

	@Test
	@DisplayName("로그인 없이 탈퇴하면 401")
	void requiresLogin() throws Exception {
		assertThat(withdraw(null, PASSWORD).statusCode()).isEqualTo(401);
	}

	// ------------------------------------------------------------ helpers

	// 첫 코스로 참가 신청, 책 1권, 기록 1건
	private void addRecords(long userId) {
		Map<String, Object> course = jdbc.queryForMap("SELECT id, round_id FROM courses ORDER BY id LIMIT 1");
		long enrollmentId = jdbc.queryForObject(
				"INSERT INTO enrollments (user_id, round_id, course_id) VALUES (?, ?, ?) RETURNING id",
				Long.class, userId, course.get("round_id"), course.get("id"));
		bookId = jdbc.queryForObject(
				"INSERT INTO books (title, author, total_pages) VALUES ('탈퇴 테스트 책', '저자', 100) RETURNING id", Long.class);
		long enrollmentBookId = jdbc.queryForObject(
				"INSERT INTO enrollment_books (enrollment_id, book_id) VALUES (?, ?) RETURNING id",
				Long.class, enrollmentId, bookId);
		jdbc.update("INSERT INTO reading_logs (enrollment_book_id, start_page, end_page, read_date, review) "
				+ "VALUES (?, 1, 10, CURRENT_DATE, '서평')", enrollmentBookId);
		// 코스 변경 이력 (F-0202). 같은 회차에 다른 코스가 있을 때만
		jdbc.update("""
				INSERT INTO enrollment_course_changes (enrollment_id, from_course_id, to_course_id)
				SELECT ?, ?, c.id FROM courses c WHERE c.round_id = ? AND c.id <> ? ORDER BY c.id LIMIT 1""",
				enrollmentId, course.get("id"), course.get("round_id"), course.get("id"));
	}

	private String body(String name) {
		return """
				{"name":"%s","phone":"%s"}""".formatted(name, phone);
	}

	private Long userId() {
		return jdbc.queryForList("SELECT id FROM users WHERE phone = ?", Long.class, phone).stream().findFirst().orElse(null);
	}

	private int count(String sql, Object arg) {
		return jdbc.queryForObject(sql, Integer.class, arg);
	}

	private HttpResponse<String> signup() throws Exception {
		return post("/api/auth/signup", null, """
				{"loginId":"%s","name":"홍길동","phone":"%s","password":"%s","privacyAgreed":true,"consentFormVersion":3,"loanMemberNo":"12345678901234","adultConfirmed":true}"""
				.formatted(loginId, phone, PASSWORD));
	}

	private HttpResponse<String> withdraw(String token, String password) throws Exception {
		return post("/api/users/me/withdrawal", token, """
				{"password":"%s"}""".formatted(password));
	}

	private static String token(String body) {
		Matcher m = TOKEN.matcher(body);
		assertThat(m.find()).as("응답에 token이 있어야 함").isTrue();
		return m.group(1);
	}

	private HttpResponse<String> get(String path, String token) throws Exception {
		HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).GET();
		if (token != null) {
			b.header("Authorization", "Bearer " + token);
		}
		return http.send(b.build(), HttpResponse.BodyHandlers.ofString());
	}

	private HttpResponse<String> post(String path, String token, String json) throws Exception {
		HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
				.header("Content-Type", "application/json")
				.POST(HttpRequest.BodyPublishers.ofString(json));
		if (token != null) {
			b.header("Authorization", "Bearer " + token);
		}
		return http.send(b.build(), HttpResponse.BodyHandlers.ofString());
	}
}
