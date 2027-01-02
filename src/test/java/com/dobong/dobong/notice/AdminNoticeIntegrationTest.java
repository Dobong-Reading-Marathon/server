package com.dobong.dobong.notice;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Timestamp;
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

// 관리자의 공지사항 등록·수정·삭제 테스트. 실행 전에 로컬 DB가 켜져 있어야 한다
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class AdminNoticeIntegrationTest {

	private static final Pattern TOKEN = Pattern.compile("\"token\"\\s*:\\s*\"([^\"]+)\"");
	private static final String ADMIN_PASSWORD = "notice-admin-2027!";

	@Value("${local.server.port}")
	private int port;

	@Autowired
	private JdbcTemplate jdbc;

	private final HttpClient http = HttpClient.newHttpClient();
	private String adminLoginId;
	private String phone;
	// 테스트마다 다른 글자. 이 테스트가 만든 공지만 찾고 지운다
	private String title;
	private String content;

	@BeforeEach
	void setUp() {
		int n = ThreadLocalRandom.current().nextInt(1_000_000, 10_000_000);
		adminLoginId = "notice" + n;
		phone = "0107" + n;
		title = "테스트 공지 " + n;
		content = "테스트 내용 " + n;
		jdbc.update("INSERT INTO admins (login_id, password_hash, name) VALUES (?, ?, '공지관리자')",
				adminLoginId, new BCryptPasswordEncoder().encode(ADMIN_PASSWORD));
	}

	@AfterEach
	void cleanUp() {
		jdbc.update("DELETE FROM notices WHERE title LIKE ? OR content LIKE ?", title + "%", content + "%");
		jdbc.update("DELETE FROM users WHERE phone = ?", phone);
		jdbc.update("DELETE FROM admins WHERE login_id = ?", adminLoginId);
	}

	@Test
	@DisplayName("공지를 등록하면 201과 id를 주고, 제목, 내용, 시각이 저장된다")
	void createSaves() throws Exception {
		HttpResponse<String> response = create(adminLogin(), body(title, content));

		assertThat(response.statusCode()).isEqualTo(201);
		Map<String, Object> saved = jdbc.queryForMap(
				"SELECT id, content, created_at, updated_at FROM notices WHERE title = ?", title);
		assertThat(response.body()).isEqualTo("{\"id\":" + saved.get("id") + "}");
		assertThat(saved.get("content")).isEqualTo(content);
		assertThat(saved.get("created_at")).isNotNull();
		assertThat(saved.get("updated_at")).isEqualTo(saved.get("created_at"));
	}

	@Test
	@DisplayName("제목이나 내용이 빈칸이거나 없으면 400이고 저장되지 않는다")
	void blankTextIsRejected() throws Exception {
		String adminToken = adminLogin();

		assertThat(create(adminToken, body("   ", content)).statusCode()).isEqualTo(400);
		assertThat(create(adminToken, body(title, "   ")).statusCode()).isEqualTo(400);
		assertThat(create(adminToken, "{\"content\":\"" + content + "\"}").statusCode()).isEqualTo(400);
		assertThat(create(adminToken, "{\"title\":\"" + title + "\"}").statusCode()).isEqualTo(400);

		assertNotSaved();
	}

	@Test
	@DisplayName("제목은 200자까지 등록되고, 201자면 400이고 저장되지 않는다")
	void titleLengthIsLimited() throws Exception {
		String adminToken = adminLogin();

		assertThat(create(adminToken, body("가".repeat(201), content)).statusCode()).isEqualTo(400);
		assertNotSaved();

		assertThat(create(adminToken, body("가".repeat(200), content)).statusCode()).isEqualTo(201);
	}

	@Test
	@DisplayName("참가자 토큰이거나 로그인하지 않았으면 401이고 저장되지 않는다")
	void onlyAdminCanCreate() throws Exception {
		String userToken = signup();

		assertThat(create(userToken, body(title, content)).statusCode()).isEqualTo(401);
		assertThat(create(null, body(title, content)).statusCode()).isEqualTo(401);

		assertNotSaved();
	}

	@Test
	@DisplayName("공지를 수정하면 204이고, 제목, 내용, 수정 시각만 바뀐다")
	void updateSaves() throws Exception {
		Long id = insertNotice();
		Map<String, Object> before = findNotice(id);

		HttpResponse<String> response = update(adminLogin(), id, body(title + " 수정", content + " 수정"));

		assertThat(response.statusCode()).isEqualTo(204);
		assertThat(response.body()).isEmpty();
		Map<String, Object> after = findNotice(id);
		assertThat(after.get("title")).isEqualTo(title + " 수정");
		assertThat(after.get("content")).isEqualTo(content + " 수정");
		assertThat(after.get("created_at")).isEqualTo(before.get("created_at"));
		assertThat((Timestamp) after.get("updated_at")).isAfter((Timestamp) before.get("updated_at"));
	}

	@Test
	@DisplayName("수정할 때 제목이나 내용이 빈칸이거나 없거나, 제목이 201자면 400이고 바뀌지 않는다")
	void invalidUpdateIsRejected() throws Exception {
		Long id = insertNotice();
		Map<String, Object> before = findNotice(id);
		String adminToken = adminLogin();

		assertThat(update(adminToken, id, body("   ", content)).statusCode()).isEqualTo(400);
		assertThat(update(adminToken, id, body(title, "   ")).statusCode()).isEqualTo(400);
		assertThat(update(adminToken, id, "{\"content\":\"" + content + "\"}").statusCode()).isEqualTo(400);
		assertThat(update(adminToken, id, "{\"title\":\"" + title + "\"}").statusCode()).isEqualTo(400);
		assertThat(update(adminToken, id, body("가".repeat(201), content)).statusCode()).isEqualTo(400);

		assertThat(findNotice(id)).isEqualTo(before);
	}

	@Test
	@DisplayName("없는 공지를 수정하면 404")
	void updateNotFound() throws Exception {
		HttpResponse<String> response = update(adminLogin(), Long.MAX_VALUE, body(title, content));

		assertThat(response.statusCode()).isEqualTo(404);
		assertThat(response.body()).contains("NOTICE_NOT_FOUND");
	}

	@Test
	@DisplayName("참가자 토큰이거나 로그인하지 않았으면 수정도 401이고 바뀌지 않는다")
	void onlyAdminCanUpdate() throws Exception {
		Long id = insertNotice();
		Map<String, Object> before = findNotice(id);
		String json = body(title + " 수정", content + " 수정");

		assertThat(update(signup(), id, json).statusCode()).isEqualTo(401);
		assertThat(update(null, id, json).statusCode()).isEqualTo(401);

		assertThat(findNotice(id)).isEqualTo(before);
	}

	@Test
	@DisplayName("공지를 삭제하면 204이고, 그 공지만 지워진다")
	void deleteRemoves() throws Exception {
		Long id = insertNotice();
		Long otherId = insertNotice();

		HttpResponse<String> response = delete(adminLogin(), id);

		assertThat(response.statusCode()).isEqualTo(204);
		assertThat(response.body()).isEmpty();
		assertThat(exists(id)).isFalse();
		assertThat(exists(otherId)).isTrue();
	}

	@Test
	@DisplayName("없는 공지나 이미 지운 공지를 삭제하면 404")
	void deleteNotFound() throws Exception {
		String adminToken = adminLogin();
		Long id = insertNotice();
		assertThat(delete(adminToken, id).statusCode()).isEqualTo(204);

		HttpResponse<String> again = delete(adminToken, id);
		assertThat(again.statusCode()).isEqualTo(404);
		assertThat(again.body()).contains("NOTICE_NOT_FOUND");
		assertThat(delete(adminToken, Long.MAX_VALUE).statusCode()).isEqualTo(404);
	}

	@Test
	@DisplayName("참가자 토큰이거나 로그인하지 않았으면 삭제도 401이고 지워지지 않는다")
	void onlyAdminCanDelete() throws Exception {
		Long id = insertNotice();

		assertThat(delete(signup(), id).statusCode()).isEqualTo(401);
		assertThat(delete(null, id).statusCode()).isEqualTo(401);

		assertThat(exists(id)).isTrue();
	}

	// 하루 전에 쓴 공지를 DB에 바로 넣고 id 받기
	private Long insertNotice() {
		return jdbc.queryForObject("""
				INSERT INTO notices (title, content, created_at, updated_at)
				VALUES (?, ?, now() - interval '1 day', now() - interval '1 day') RETURNING id""",
				Long.class, title, content);
	}

	private Map<String, Object> findNotice(Long id) {
		return jdbc.queryForMap("SELECT title, content, created_at, updated_at FROM notices WHERE id = ?", id);
	}

	private boolean exists(Long id) {
		return jdbc.queryForObject("SELECT count(*) FROM notices WHERE id = ?", Integer.class, id) > 0;
	}

	// 이 테스트가 보낸 공지가 저장되지 않았는지 확인
	private void assertNotSaved() {
		Integer count = jdbc.queryForObject(
				"SELECT count(*) FROM notices WHERE title = ? OR content = ?", Integer.class, title, content);
		assertThat(count).isZero();
	}

	private static String body(String title, String content) {
		return """
				{"title":"%s","content":"%s"}""".formatted(title, content);
	}

	private HttpResponse<String> create(String token, String json) throws Exception {
		return post("/api/admin/notices", token, json);
	}

	private HttpResponse<String> update(String token, Long id, String json) throws Exception {
		return send("PATCH", "/api/admin/notices/" + id, token, json);
	}

	private HttpResponse<String> delete(String token, Long id) throws Exception {
		return send("DELETE", "/api/admin/notices/" + id, token, "");
	}

	private String adminLogin() throws Exception {
		return token(post("/api/admin/auth/login", null, """
				{"loginId":"%s","password":"%s"}""".formatted(adminLoginId, ADMIN_PASSWORD)));
	}

	private String signup() throws Exception {
		return token(post("/api/auth/signup", null, """
				{"loginId":"t%1$s","name":"홍길동","phone":"%1$s","password":"reading2027!","privacyAgreed":true,"consentFormVersion":3,"loanMemberNo":"12345678901234","adultConfirmed":true}""".formatted(phone)));
	}

	private static String token(HttpResponse<String> response) {
		assertThat(response.statusCode()).isBetween(200, 201);
		Matcher m = TOKEN.matcher(response.body());
		assertThat(m.find()).as("응답에 token이 있어야 함").isTrue();
		return m.group(1);
	}

	private HttpResponse<String> post(String path, String token, String json) throws Exception {
		return send("POST", path, token, json);
	}

	private HttpResponse<String> send(String method, String path, String token, String json) throws Exception {
		HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
				.header("Content-Type", "application/json")
				.method(method, HttpRequest.BodyPublishers.ofString(json));
		if (token != null) {
			b.header("Authorization", "Bearer " + token);
		}
		return http.send(b.build(), HttpResponse.BodyHandlers.ofString());
	}
}
