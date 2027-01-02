package com.dobong.dobong.faq;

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

/**
 * 실제 서버를 띄우고 HTTP로 관리자의 자주 묻는 질문 등록·목록·수정·삭제를 확인한다. 실행 전에 로컬 DB가 켜져 있어야 한다.
 * 테스트가 만든 FAQ, 회원, 관리자는 끝나고 지운다.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class AdminFaqIntegrationTest {

	private static final Pattern TOKEN = Pattern.compile("\"token\"\\s*:\\s*\"([^\"]+)\"");
	private static final String ADMIN_PASSWORD = "faq-admin-2027!";

	@Value("${local.server.port}")
	private int port;

	@Autowired
	private JdbcTemplate jdbc;

	private final HttpClient http = HttpClient.newHttpClient();
	private String adminLoginId;
	private String phone;
	// 테스트마다 다른 글자. 이 테스트가 만든 FAQ만 찾고 지우려고 쓴다
	private String question;
	private String answer;

	@BeforeEach
	void setUp() {
		int n = ThreadLocalRandom.current().nextInt(1_000_000, 10_000_000);
		adminLoginId = "faq" + n;
		phone = "0107" + n;
		question = "테스트 질문 " + n;
		answer = "테스트 답변 " + n;
		jdbc.update("INSERT INTO admins (login_id, password_hash, name) VALUES (?, ?, 'FAQ관리자')",
				adminLoginId, new BCryptPasswordEncoder().encode(ADMIN_PASSWORD));
	}

	@AfterEach
	void cleanUp() {
		jdbc.update("DELETE FROM faqs WHERE question = ? OR answer = ?", question, answer);
		jdbc.update("DELETE FROM users WHERE phone = ?", phone);
		jdbc.update("DELETE FROM admins WHERE login_id = ?", adminLoginId);
	}

	@Test
	@DisplayName("FAQ를 등록하면 201과 id를 주고, 파트, 질문, 답변, 시각이 저장된다")
	void createSaves() throws Exception {
		HttpResponse<String> response = create(adminLogin(), body("COURSE", question, answer));

		assertThat(response.statusCode()).isEqualTo(201);
		Map<String, Object> saved = jdbc.queryForMap(
				"SELECT id, category, answer, created_at, updated_at FROM faqs WHERE question = ?", question);
		assertThat(response.body()).isEqualTo("{\"id\":" + saved.get("id") + "}");
		assertThat(saved.get("category")).isEqualTo("COURSE");
		assertThat(saved.get("answer")).isEqualTo(answer);
		assertThat(saved.get("created_at")).isNotNull();
		assertThat(saved.get("updated_at")).isEqualTo(saved.get("created_at"));
	}

	@Test
	@DisplayName("질문이나 답변이 빈칸이면 400이고 저장되지 않는다")
	void blankTextIsRejected() throws Exception {
		String adminToken = adminLogin();

		assertThat(create(adminToken, body("COURSE", "   ", answer)).statusCode()).isEqualTo(400);
		assertThat(create(adminToken, body("COURSE", question, "   ")).statusCode()).isEqualTo(400);

		assertNotSaved();
	}

	@Test
	@DisplayName("질문 파트가 없거나 정해진 값이 아니면 400이고 저장되지 않는다")
	void wrongCategoryIsRejected() throws Exception {
		String adminToken = adminLogin();
		String noCategory = """
				{"question":"%s","answer":"%s"}""".formatted(question, answer);

		assertThat(create(adminToken, noCategory).statusCode()).isEqualTo(400);
		assertThat(create(adminToken, body("WRONG", question, answer)).statusCode()).isEqualTo(400);

		assertNotSaved();
	}

	@Test
	@DisplayName("참가자 토큰이거나 로그인하지 않았으면 401이고 저장되지 않는다")
	void onlyAdminCanCreate() throws Exception {
		String userToken = signup();

		assertThat(create(userToken, body("COURSE", question, answer)).statusCode()).isEqualTo(401);
		assertThat(create(null, body("COURSE", question, answer)).statusCode()).isEqualTo(401);

		assertNotSaved();
	}

	@Test
	@DisplayName("관리자 목록은 등록된 FAQ를 최신순으로 보여 준다")
	void getAll() throws Exception {
		Long first = insertFaq();
		Long second = insertFaq();

		HttpResponse<String> response = send("GET", "/api/admin/faqs", adminLogin(), "");

		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(response.body()).contains(question, answer);
		assertThat(response.body().indexOf("\"id\":" + second + ",")).isNotNegative()
				.isLessThan(response.body().indexOf("\"id\":" + first + ","));
	}

	@Test
	@DisplayName("참가자 토큰이거나 로그인하지 않았으면 관리자 목록은 401")
	void onlyAdminCanGetAll() throws Exception {
		assertThat(send("GET", "/api/admin/faqs", signup(), "").statusCode()).isEqualTo(401);
		assertThat(send("GET", "/api/admin/faqs", null, "").statusCode()).isEqualTo(401);
	}

	@Test
	@DisplayName("FAQ를 수정하면 204이고, 파트, 질문, 수정 시각이 바뀐다")
	void updateChanges() throws Exception {
		Long id = insertFaq();
		Map<String, Object> before = findFaq(id);

		HttpResponse<String> response = update(adminLogin(), id, body("RECORD", question + " 수정", answer));

		assertThat(response.statusCode()).isEqualTo(204);
		assertThat(response.body()).isEmpty();
		Map<String, Object> after = findFaq(id);
		assertThat(after.get("category")).isEqualTo("RECORD");
		assertThat(after.get("question")).isEqualTo(question + " 수정");
		assertThat(after.get("created_at")).isEqualTo(before.get("created_at"));
		assertThat((Timestamp) after.get("updated_at")).isAfter((Timestamp) before.get("updated_at"));
	}

	@Test
	@DisplayName("답변만 바꿔서 수정할 수 있다")
	void updateAnswer() throws Exception {
		Long id = insertFaq();

		assertThat(update(adminLogin(), id, body("COURSE", question, answer + " 수정")).statusCode()).isEqualTo(204);

		assertThat(findFaq(id).get("question")).isEqualTo(question);
		assertThat(findFaq(id).get("answer")).isEqualTo(answer + " 수정");
	}

	@Test
	@DisplayName("수정할 때 질문이나 답변이 빈칸이거나 파트가 없거나 틀리면 400이고 바뀌지 않는다")
	void invalidUpdateIsRejected() throws Exception {
		Long id = insertFaq();
		Map<String, Object> before = findFaq(id);
		String adminToken = adminLogin();
		String noCategory = """
				{"question":"%s","answer":"%s"}""".formatted(question, answer);

		assertThat(update(adminToken, id, body("RECORD", "   ", answer)).statusCode()).isEqualTo(400);
		assertThat(update(adminToken, id, body("RECORD", question, "   ")).statusCode()).isEqualTo(400);
		assertThat(update(adminToken, id, body("WRONG", question, answer)).statusCode()).isEqualTo(400);
		assertThat(update(adminToken, id, noCategory).statusCode()).isEqualTo(400);

		assertThat(findFaq(id)).isEqualTo(before);
	}

	@Test
	@DisplayName("없는 FAQ를 수정하면 404")
	void updateNotFound() throws Exception {
		HttpResponse<String> response = update(adminLogin(), Long.MAX_VALUE, body("COURSE", question, answer));

		assertThat(response.statusCode()).isEqualTo(404);
		assertThat(response.body()).contains("FAQ_NOT_FOUND");
	}

	@Test
	@DisplayName("FAQ를 삭제하면 204이고, 그 FAQ만 지워진다")
	void deleteRemoves() throws Exception {
		Long id = insertFaq();
		Long otherId = insertFaq();

		HttpResponse<String> response = delete(adminLogin(), id);

		assertThat(response.statusCode()).isEqualTo(204);
		assertThat(response.body()).isEmpty();
		assertThat(exists(id)).isFalse();
		assertThat(exists(otherId)).isTrue();
	}

	@Test
	@DisplayName("없는 FAQ나 이미 지운 FAQ를 삭제하면 404")
	void deleteNotFound() throws Exception {
		String adminToken = adminLogin();
		Long id = insertFaq();
		assertThat(delete(adminToken, id).statusCode()).isEqualTo(204);

		HttpResponse<String> again = delete(adminToken, id);
		assertThat(again.statusCode()).isEqualTo(404);
		assertThat(again.body()).contains("FAQ_NOT_FOUND");
	}

	@Test
	@DisplayName("참가자 토큰이거나 로그인하지 않았으면 수정·삭제도 401이고 그대로 남는다")
	void onlyAdminCanUpdateAndDelete() throws Exception {
		Long id = insertFaq();
		Map<String, Object> before = findFaq(id);
		String userToken = signup();
		String json = body("RECORD", question + " 수정", answer);

		assertThat(update(userToken, id, json).statusCode()).isEqualTo(401);
		assertThat(update(null, id, json).statusCode()).isEqualTo(401);
		assertThat(delete(userToken, id).statusCode()).isEqualTo(401);
		assertThat(delete(null, id).statusCode()).isEqualTo(401);

		assertThat(findFaq(id)).isEqualTo(before);
	}

	// 하루 전에 쓴 FAQ를 DB에 바로 넣고 id 받기
	private Long insertFaq() {
		return jdbc.queryForObject("""
				INSERT INTO faqs (category, question, answer, created_at, updated_at)
				VALUES ('COURSE', ?, ?, now() - interval '1 day', now() - interval '1 day') RETURNING id""",
				Long.class, question, answer);
	}

	private Map<String, Object> findFaq(Long id) {
		return jdbc.queryForMap("SELECT * FROM faqs WHERE id = ?", id);
	}

	private boolean exists(Long id) {
		return jdbc.queryForObject("SELECT count(*) FROM faqs WHERE id = ?", Integer.class, id) > 0;
	}

	// 이 테스트가 보낸 FAQ가 저장되지 않았는지 확인
	private void assertNotSaved() {
		Integer count = jdbc.queryForObject(
				"SELECT count(*) FROM faqs WHERE question = ? OR answer = ?", Integer.class, question, answer);
		assertThat(count).isZero();
	}

	private static String body(String category, String question, String answer) {
		return """
				{"category":"%s","question":"%s","answer":"%s"}""".formatted(category, question, answer);
	}

	private HttpResponse<String> create(String token, String json) throws Exception {
		return post("/api/admin/faqs", token, json);
	}

	private HttpResponse<String> update(String token, Long id, String json) throws Exception {
		return send("PATCH", "/api/admin/faqs/" + id, token, json);
	}

	private HttpResponse<String> delete(String token, Long id) throws Exception {
		return send("DELETE", "/api/admin/faqs/" + id, token, "");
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
