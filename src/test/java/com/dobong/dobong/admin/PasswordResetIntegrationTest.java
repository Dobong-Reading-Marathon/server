package com.dobong.dobong.admin;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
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
 * [F-0105] 관리자 초기화 → 임시 로그인 → 변경 전용 → 비밀번호 변경까지 HTTP로 확인. 로컬 DB 필요.
 * 관리자와 참가자를 SQL로 직접 만들고 끝나면 지움 (참가자가 관리자를 참조하므로 참가자 먼저)
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class PasswordResetIntegrationTest {

	private static final String ADMIN_PASSWORD = "admin-pass-2027";
	private static final String USER_PASSWORD = "reading2027!";
	private static final Pattern TOKEN = Pattern.compile("\"token\"\\s*:\\s*\"([^\"]+)\"");
	private static final Pattern TEMP = Pattern.compile("\"temporaryPassword\"\\s*:\\s*\"([^\"]+)\"");

	@Value("${local.server.port}")
	private int port;

	@Autowired
	private JdbcTemplate jdbc;

	private final HttpClient http = HttpClient.newHttpClient();
	private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
	private String adminLoginId;
	private String phone;
	private String loginId;

	@BeforeEach
	void setUp() {
		adminLoginId = "reset-admin-" + ThreadLocalRandom.current().nextInt(1_000_000);
		phone = "0106" + String.format("%07d", ThreadLocalRandom.current().nextInt(10_000_000));
		// 아이디에 전화번호를 넣지 않음 (응답에 전화번호가 없는지 확인하므로)
		loginId = "pwreset" + ThreadLocalRandom.current().nextInt(1_000_000_000);
		jdbc.update("INSERT INTO admins (login_id, password_hash, name) VALUES (?, ?, '테스트관리자')",
				adminLoginId, encoder.encode(ADMIN_PASSWORD));
		jdbc.update("""
				INSERT INTO users (login_id, name, phone, password_hash, privacy_agreed_at, privacy_agreed_version)
				VALUES (?, '홍길동', ?, ?, now(), 1)""", loginId, phone, encoder.encode(USER_PASSWORD));
	}

	@AfterEach
	void cleanUp() {
		jdbc.update("DELETE FROM users WHERE phone = ?", phone);
		jdbc.update("DELETE FROM admins WHERE login_id = ?", adminLoginId);
	}

	@Test
	@DisplayName("초기화 → 기존 로그인 해제 → 임시 로그인은 변경 전용(403) → 비밀번호 변경 → 모든 기능 사용")
	void fullFlow() throws Exception {
		String oldToken = token(userLogin(USER_PASSWORD).body());
		String adminToken = token(post("/api/admin/auth/login", null, """
				{"loginId":"%s","password":"%s"}""".formatted(adminLoginId, ADMIN_PASSWORD)).body());

		HttpResponse<String> reset = post("/api/admin/password-resets", adminToken, """
				{"name":"홍길동","phone":"%s"}""".formatted(phone));
		assertThat(reset.statusCode()).isEqualTo(200);
		assertThat(reset.headers().firstValue("Cache-Control")).hasValueSatisfying(v -> assertThat(v).contains("no-store"));
		assertThat(reset.body()).contains("\"loginId\":\"" + loginId + "\"")
				.doesNotContain(phone).doesNotContain("\"phone\"");
		String temp = match(TEMP, reset.body());

		// 초기화하면 기존 로그인은 끊김, 예전 비밀번호로는 로그인 안 됨
		assertThat(get("/api/users/me", oldToken).statusCode()).isEqualTo(401);
		assertThat(userLogin(USER_PASSWORD).statusCode()).isEqualTo(401);

		// 임시 비밀번호 로그인: 변경 전용
		HttpResponse<String> tempLogin = userLogin(temp);
		assertThat(tempLogin.statusCode()).isEqualTo(200);
		assertThat(tempLogin.body()).contains("\"mustChangePassword\":true");
		String tempToken = token(tempLogin.body());

		HttpResponse<String> blocked = get("/api/enrollments/current", tempToken);
		assertThat(blocked.statusCode()).isEqualTo(403);
		assertThat(blocked.body()).contains("PASSWORD_CHANGE_REQUIRED");
		assertThat(get("/api/users/me", tempToken).statusCode()).isEqualTo(200);

		// 현재 비밀번호가 틀리면 400, 맞으면 204
		assertThat(changePassword(tempToken, "wrong-pass1!", "newpass2028!").statusCode()).isEqualTo(400);
		assertThat(changePassword(tempToken, temp, "newpass2028!").statusCode()).isEqualTo(204);

		// 같은 토큰이 이제 일반 로그인: 다른 기능도 403이 아님
		int after = get("/api/enrollments/current", tempToken).statusCode();
		assertThat(after).isNotIn(401, 403);
		assertThat(get("/api/users/me", tempToken).body()).contains("\"mustChangePassword\":false");

		// 임시 비밀번호로는 더 이상 로그인 안 됨, 새 비밀번호로 됨
		assertThat(userLogin(temp).statusCode()).isEqualTo(401);
		assertThat(userLogin("newpass2028!").statusCode()).isEqualTo(200);

		Long resetBy = jdbc.queryForObject("SELECT password_reset_by FROM users WHERE phone = ?", Long.class, phone);
		Long adminId = jdbc.queryForObject("SELECT id FROM admins WHERE login_id = ?", Long.class, adminLoginId);
		assertThat(resetBy).isEqualTo(adminId);
	}

	@Test
	@DisplayName("관리자가 직접 정한 임시 비밀번호로도 초기화된다. 규칙에 맞지 않으면 400, 이름이 다르면 404")
	void directAndErrors() throws Exception {
		String adminToken = adminToken();

		assertThat(post("/api/admin/password-resets", adminToken, """
				{"name":"홍길동","phone":"%s","temporaryPassword":"1234abcd"}""".formatted(phone)).body())
				.contains("INVALID_PASSWORD");
		assertThat(post("/api/admin/password-resets", adminToken, """
				{"name":"홍길순","phone":"%s"}""".formatted(phone)).statusCode()).isEqualTo(404);

		HttpResponse<String> direct = post("/api/admin/password-resets", adminToken, """
				{"name":"홍길동","phone":"%s","temporaryPassword":"dobong2027!"}""".formatted(phone));
		assertThat(direct.statusCode()).isEqualTo(200);
		assertThat(userLogin("dobong2027!").body()).contains("\"mustChangePassword\":true");
	}

	@Test
	@DisplayName("임시 비밀번호가 만료되면 로그인 401 TEMP_PASSWORD_EXPIRED")
	void expired() throws Exception {
		String temp = match(TEMP, post("/api/admin/password-resets", adminToken(), """
				{"name":"홍길동","phone":"%s"}""".formatted(phone)).body());
		jdbc.update("UPDATE users SET temp_password_expires_at = now() - interval '1 minute' WHERE phone = ?", phone);

		HttpResponse<String> login = userLogin(temp);
		assertThat(login.statusCode()).isEqualTo(401);
		assertThat(login.body()).contains("TEMP_PASSWORD_EXPIRED");
	}

	@Test
	@DisplayName("참가자 토큰이나 토큰 없이 초기화하면 401")
	void adminOnly() throws Exception {
		String userToken = token(userLogin(USER_PASSWORD).body());
		String body = """
				{"name":"홍길동","phone":"%s"}""".formatted(phone);

		assertThat(post("/api/admin/password-resets", userToken, body).statusCode()).isEqualTo(401);
		assertThat(post("/api/admin/password-resets", null, body).statusCode()).isEqualTo(401);
	}

	// ------------------------------------------------------------ helpers

	private String adminToken() throws Exception {
		return token(post("/api/admin/auth/login", null, """
				{"loginId":"%s","password":"%s"}""".formatted(adminLoginId, ADMIN_PASSWORD)).body());
	}

	private HttpResponse<String> userLogin(String password) throws Exception {
		return post("/api/auth/login", null, """
				{"loginId":"%s","password":"%s"}""".formatted(loginId, password));
	}

	private HttpResponse<String> changePassword(String token, String current, String next) throws Exception {
		HttpRequest req = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/users/me/password"))
				.header("Content-Type", "application/json")
				.header("Authorization", "Bearer " + token)
				.PUT(HttpRequest.BodyPublishers.ofString("""
						{"currentPassword":"%s","newPassword":"%s"}""".formatted(current, next)))
				.build();
		return http.send(req, HttpResponse.BodyHandlers.ofString());
	}

	private static String token(String body) {
		return match(TOKEN, body);
	}

	private static String match(Pattern pattern, String body) {
		Matcher m = pattern.matcher(body);
		assertThat(m.find()).as("응답에 값이 있어야 함: " + pattern).isTrue();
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
