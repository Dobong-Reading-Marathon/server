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
 * 관리자 계정 추가 → 임시 로그인(변경 전용) → 비밀번호 변경 → 권한 → 사용 중지·다시 사용 → 초기화를 HTTP로 확인. 로컬 DB 필요.
 * 최고 관리자는 SQL로 만들고, 끝나면 이 테스트가 만든 계정을 먼저 지운 뒤 최고 관리자를 지움 (created_by 참조)
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class AdminAccountIntegrationTest {

	private static final String SUPER_PASSWORD = "head-pass-2027!";
	private static final String NEW_PASSWORD = "library2027!";
	private static final Pattern TOKEN = Pattern.compile("\"token\"\\s*:\\s*\"([^\"]+)\"");
	private static final Pattern TEMP = Pattern.compile("\"temporaryPassword\"\\s*:\\s*\"([^\"]+)\"");
	private static final Pattern ID = Pattern.compile("\"id\"\\s*:\\s*(\\d+)");

	@Value("${local.server.port}")
	private int port;

	@Autowired
	private JdbcTemplate jdbc;

	private final HttpClient http = HttpClient.newHttpClient();
	private String superLoginId;
	private Long superId;
	private String staffLoginId;

	@BeforeEach
	void setUp() {
		int n = ThreadLocalRandom.current().nextInt(1_000_000);
		superLoginId = "head" + n;
		staffLoginId = "staff" + n;
		jdbc.update("INSERT INTO admins (login_id, password_hash, name, role) VALUES (?, ?, '최고관리자', 'SUPER')",
				superLoginId, new BCryptPasswordEncoder().encode(SUPER_PASSWORD));
		superId = jdbc.queryForObject("SELECT id FROM admins WHERE login_id = ?", Long.class, superLoginId);
	}

	@AfterEach
	void cleanUp() {
		jdbc.update("DELETE FROM admins WHERE created_by = ?", superId);
		jdbc.update("DELETE FROM admins WHERE id = ?", superId);
	}

	@Test
	@DisplayName("추가 → 임시 로그인은 변경 전용 → 비밀번호 변경 → 일반 관리자는 계정 관리 403")
	void createAndFirstLogin() throws Exception {
		String superToken = token(login(superLoginId, SUPER_PASSWORD).body());

		HttpResponse<String> created = post("/api/admin/accounts", superToken, """
				{"loginId":"%s","name":"김관리","role":"STAFF"}""".formatted(staffLoginId.toUpperCase()));
		assertThat(created.statusCode()).isEqualTo(201);
		assertThat(created.headers().firstValue("Cache-Control")).hasValueSatisfying(v -> assertThat(v).contains("no-store"));
		assertThat(created.body()).contains("\"loginId\":\"" + staffLoginId + "\"").contains("\"role\":\"STAFF\"");
		String temp = match(TEMP, created.body());

		// 같은 아이디는 409
		assertThat(post("/api/admin/accounts", superToken, """
				{"loginId":"%s","name":"김관리","role":"STAFF"}""".formatted(staffLoginId)).statusCode()).isEqualTo(409);

		// 임시 비밀번호로 로그인: 내 정보만, 다른 관리자 기능은 403 PASSWORD_CHANGE_REQUIRED
		HttpResponse<String> tempLogin = login(staffLoginId, temp);
		assertThat(tempLogin.statusCode()).isEqualTo(200);
		assertThat(tempLogin.body()).contains("\"mustChangePassword\":true");
		String staffToken = token(tempLogin.body());
		HttpResponse<String> blocked = get("/api/admin/submissions", staffToken);
		assertThat(blocked.statusCode()).isEqualTo(403);
		assertThat(blocked.body()).contains("PASSWORD_CHANGE_REQUIRED");
		assertThat(get("/api/admin/me", staffToken).statusCode()).isEqualTo(200);

		// 비밀번호 변경 → 같은 토큰으로 관리자 기능 사용, 계정 관리는 최고 관리자만이라 403 FORBIDDEN
		assertThat(changePassword(staffToken, "wrong-pass1!", NEW_PASSWORD).statusCode()).isEqualTo(400);
		assertThat(changePassword(staffToken, temp, NEW_PASSWORD).statusCode()).isEqualTo(204);
		assertThat(get("/api/admin/submissions", staffToken).statusCode()).isNotIn(401, 403);
		assertThat(get("/api/admin/me", staffToken).body()).contains("\"mustChangePassword\":false");
		HttpResponse<String> forbidden = get("/api/admin/accounts", staffToken);
		assertThat(forbidden.statusCode()).isEqualTo(403);
		assertThat(forbidden.body()).contains("\"FORBIDDEN\"");

		// 임시 비밀번호로는 더 이상 로그인 안 됨
		assertThat(login(staffLoginId, temp).statusCode()).isEqualTo(401);
		assertThat(login(staffLoginId, NEW_PASSWORD).statusCode()).isEqualTo(200);

		// 목록: 비밀번호 해시는 없음, 만든 사람과 마지막 로그인 기록
		HttpResponse<String> list = get("/api/admin/accounts", superToken);
		assertThat(list.statusCode()).isEqualTo(200);
		assertThat(list.body()).contains(staffLoginId).doesNotContain("passwordHash").doesNotContain("$2a$");
		Long createdBy = jdbc.queryForObject("SELECT created_by FROM admins WHERE login_id = ?", Long.class, staffLoginId);
		assertThat(createdBy).isEqualTo(superId);
		Integer loggedIn = jdbc.queryForObject(
				"SELECT count(*) FROM admins WHERE login_id = ? AND last_login_at IS NOT NULL", Integer.class, staffLoginId);
		assertThat(loggedIn).isEqualTo(1);
	}

	@Test
	@DisplayName("사용 중지하면 로그인 해제·로그인 불가(없는 아이디와 같은 응답), 다시 사용하면 로그인 가능")
	void disableAndEnable() throws Exception {
		String superToken = token(login(superLoginId, SUPER_PASSWORD).body());
		String staffId = createStaffAndChangePassword(superToken);
		String staffToken = token(login(staffLoginId, NEW_PASSWORD).body());

		assertThat(post("/api/admin/accounts/" + staffId + "/disable", superToken, "").statusCode()).isEqualTo(204);
		assertThat(get("/api/admin/me", staffToken).statusCode()).isEqualTo(401);
		HttpResponse<String> disabledLogin = login(staffLoginId, NEW_PASSWORD);
		assertThat(disabledLogin.statusCode()).isEqualTo(401);
		assertThat(disabledLogin.body()).isEqualTo(login(staffLoginId + "x", NEW_PASSWORD).body());

		assertThat(post("/api/admin/accounts/" + staffId + "/enable", superToken, "").statusCode()).isEqualTo(204);
		assertThat(login(staffLoginId, NEW_PASSWORD).statusCode()).isEqualTo(200);
	}

	@Test
	@DisplayName("최고 관리자가 비밀번호를 초기화하면 기존 로그인 해제, 임시 비밀번호로 다시 변경 전용 로그인")
	void resetPassword() throws Exception {
		String superToken = token(login(superLoginId, SUPER_PASSWORD).body());
		String staffId = createStaffAndChangePassword(superToken);
		String staffToken = token(login(staffLoginId, NEW_PASSWORD).body());

		HttpResponse<String> reset = post("/api/admin/accounts/" + staffId + "/password-reset", superToken, "");
		assertThat(reset.statusCode()).isEqualTo(200);
		assertThat(reset.headers().firstValue("Cache-Control")).hasValueSatisfying(v -> assertThat(v).contains("no-store"));
		String temp = match(TEMP, reset.body());

		assertThat(get("/api/admin/me", staffToken).statusCode()).isEqualTo(401);
		assertThat(login(staffLoginId, NEW_PASSWORD).statusCode()).isEqualTo(401);
		assertThat(login(staffLoginId, temp).body()).contains("\"mustChangePassword\":true");
	}

	@Test
	@DisplayName("자기 계정은 중지·초기화 400, 없는 계정 404, 참가자·토큰 없음은 401")
	void errors() throws Exception {
		String superToken = token(login(superLoginId, SUPER_PASSWORD).body());

		assertThat(post("/api/admin/accounts/" + superId + "/disable", superToken, "").body()).contains("CANNOT_CHANGE_SELF");
		assertThat(post("/api/admin/accounts/" + superId + "/password-reset", superToken, "").statusCode()).isEqualTo(400);
		assertThat(post("/api/admin/accounts/0/disable", superToken, "").statusCode()).isEqualTo(404);
		assertThat(post("/api/admin/accounts", superToken, """
				{"loginId":"kim-lib","name":"김관리","role":"STAFF"}""").body()).contains("INVALID_LOGIN_ID");
		assertThat(post("/api/admin/accounts", superToken, """
				{"loginId":"kimlib","name":"김관리","role":"OWNER"}""").statusCode()).isEqualTo(400);
		assertThat(get("/api/admin/accounts", null).statusCode()).isEqualTo(401);
	}

	// ------------------------------------------------------------ helpers

	// 일반 관리자를 만들고 첫 로그인에서 NEW_PASSWORD로 바꿈. 만든 계정 id를 돌려줌
	private String createStaffAndChangePassword(String superToken) throws Exception {
		HttpResponse<String> created = post("/api/admin/accounts", superToken, """
				{"loginId":"%s","name":"김관리","role":"STAFF"}""".formatted(staffLoginId));
		String temp = match(TEMP, created.body());
		String tempToken = token(login(staffLoginId, temp).body());
		assertThat(changePassword(tempToken, temp, NEW_PASSWORD).statusCode()).isEqualTo(204);
		return match(ID, created.body());
	}

	private HttpResponse<String> login(String id, String password) throws Exception {
		return post("/api/admin/auth/login", null, """
				{"loginId":"%s","password":"%s"}""".formatted(id, password));
	}

	private HttpResponse<String> changePassword(String token, String current, String next) throws Exception {
		return send(HttpRequest.newBuilder(uri("/api/admin/me/password"))
				.header("Content-Type", "application/json")
				.PUT(HttpRequest.BodyPublishers.ofString("""
						{"currentPassword":"%s","newPassword":"%s"}""".formatted(current, next))), token);
	}

	private HttpResponse<String> get(String path, String token) throws Exception {
		return send(HttpRequest.newBuilder(uri(path)).GET(), token);
	}

	private HttpResponse<String> post(String path, String token, String json) throws Exception {
		return send(HttpRequest.newBuilder(uri(path))
				.header("Content-Type", "application/json")
				.POST(HttpRequest.BodyPublishers.ofString(json)), token);
	}

	private HttpResponse<String> send(HttpRequest.Builder b, String token) throws Exception {
		if (token != null) {
			b.header("Authorization", "Bearer " + token);
		}
		return http.send(b.build(), HttpResponse.BodyHandlers.ofString());
	}

	private URI uri(String path) {
		return URI.create("http://localhost:" + port + path);
	}

	private static String token(String body) {
		return match(TOKEN, body);
	}

	private static String match(Pattern p, String body) {
		Matcher m = p.matcher(body);
		assertThat(m.find()).as("응답에 값이 있어야 함: " + p.pattern()).isTrue();
		return m.group(1);
	}
}
