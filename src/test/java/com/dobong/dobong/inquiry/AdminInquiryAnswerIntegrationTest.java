package com.dobong.dobong.inquiry;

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
 * 실제 서버를 띄우고 HTTP로 관리자의 답변 달기를 확인한다. 실행 전에 로컬 DB가 켜져 있어야 한다.
 * 테스트가 만든 질문, 회원, 관리자는 끝나고 지운다.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class AdminInquiryAnswerIntegrationTest {

	private static final Pattern TOKEN = Pattern.compile("\"token\"\\s*:\\s*\"([^\"]+)\"");
	private static final String ADMIN_PASSWORD = "answer-admin-2027!";

	@Value("${local.server.port}")
	private int port;

	@Autowired
	private JdbcTemplate jdbc;

	private final HttpClient http = HttpClient.newHttpClient();
	private String adminLoginId;
	private String phone;
	private long adminId;
	private long inquiryId;
	private String userToken;

	@BeforeEach
	void setUp() throws Exception {
		int n = ThreadLocalRandom.current().nextInt(1_000_000, 10_000_000);
		adminLoginId = "answer" + n;
		phone = "0107" + n;
		adminId = jdbc.queryForObject(
				"INSERT INTO admins (login_id, password_hash, name) VALUES (?, ?, '답변관리자') RETURNING id",
				Long.class, adminLoginId, new BCryptPasswordEncoder().encode(ADMIN_PASSWORD));

		userToken = signup();
		inquiryId = jdbc.queryForObject(
				"INSERT INTO inquiries (user_id, category, question) SELECT id, 'COURSE', '코스를 바꿀 수 있나요?' FROM users WHERE phone = ? RETURNING id",
				Long.class, phone);
	}

	@AfterEach
	void cleanUp() {
		// 질문이 회원과 관리자를 가리키고 있어서 질문부터 지운다
		jdbc.update("DELETE FROM inquiries WHERE user_id IN (SELECT id FROM users WHERE phone = ?)", phone);
		jdbc.update("DELETE FROM users WHERE phone = ?", phone);
		jdbc.update("DELETE FROM admins WHERE login_id = ?", adminLoginId);
	}

	@Test
	@DisplayName("답변을 달면 204이고, 답변 내용과 시각, 답변한 관리자가 저장된다")
	void answerSaves() throws Exception {
		HttpResponse<String> response = answer(inquiryId, adminLogin(), "네, 바꿀 수 있습니다.");

		assertThat(response.statusCode()).isEqualTo(204);
		Map<String, Object> saved = savedInquiry();
		assertThat(saved.get("answer")).isEqualTo("네, 바꿀 수 있습니다.");
		assertThat(saved.get("answered_at")).isNotNull();
		assertThat(saved.get("answered_by")).isEqualTo(adminId);
	}

	@Test
	@DisplayName("이미 답변한 질문에 다시 답변하면 새 내용으로 바뀐다")
	void answerAgainUpdates() throws Exception {
		String adminToken = adminLogin();
		assertThat(answer(inquiryId, adminToken, "처음 답변").statusCode()).isEqualTo(204);

		assertThat(answer(inquiryId, adminToken, "고친 답변").statusCode()).isEqualTo(204);

		assertThat(savedInquiry().get("answer")).isEqualTo("고친 답변");
	}

	@Test
	@DisplayName("답변이 빈칸이거나 없으면 400이고 저장되지 않는다")
	void blankAnswerIsRejected() throws Exception {
		String adminToken = adminLogin();

		assertThat(answer(inquiryId, adminToken, "   ").statusCode()).isEqualTo(400);
		assertThat(send("PATCH", answerPath(inquiryId), adminToken, "{}").statusCode()).isEqualTo(400);

		assertNotAnswered();
	}

	@Test
	@DisplayName("없는 질문에 답변하면 404 INQUIRY_NOT_FOUND")
	void unknownInquiryIsNotFound() throws Exception {
		HttpResponse<String> response = answer(Long.MAX_VALUE, adminLogin(), "답변입니다.");

		assertThat(response.statusCode()).isEqualTo(404);
		assertThat(response.body()).contains("INQUIRY_NOT_FOUND");
	}

	@Test
	@DisplayName("참가자 토큰이거나 로그인하지 않았으면 401이고 저장되지 않는다")
	void onlyAdminCanAnswer() throws Exception {
		assertThat(answer(inquiryId, userToken, "답변입니다.").statusCode()).isEqualTo(401);
		assertThat(answer(inquiryId, null, "답변입니다.").statusCode()).isEqualTo(401);

		assertNotAnswered();
	}

	private void assertNotAnswered() {
		Map<String, Object> saved = savedInquiry();
		assertThat(saved.get("answer")).isNull();
		assertThat(saved.get("answered_at")).isNull();
		assertThat(saved.get("answered_by")).isNull();
	}

	private Map<String, Object> savedInquiry() {
		return jdbc.queryForMap("SELECT answer, answered_at, answered_by FROM inquiries WHERE id = ?", inquiryId);
	}

	private String adminLogin() throws Exception {
		return token(send("POST", "/api/admin/auth/login", null, """
				{"loginId":"%s","password":"%s"}""".formatted(adminLoginId, ADMIN_PASSWORD)));
	}

	private String signup() throws Exception {
		return token(send("POST", "/api/auth/signup", null, """
				{"loginId":"t%1$s","name":"홍길동","phone":"%1$s","password":"reading2027!","privacyAgreed":true,"consentFormVersion":3,"loanMemberNo":"D12345","adultConfirmed":true}""".formatted(phone)));
	}

	private static String token(HttpResponse<String> response) {
		assertThat(response.statusCode()).isBetween(200, 201);
		Matcher m = TOKEN.matcher(response.body());
		assertThat(m.find()).as("응답에 token이 있어야 함").isTrue();
		return m.group(1);
	}

	private static String answerPath(long id) {
		return "/api/admin/inquiries/" + id + "/answer";
	}

	private HttpResponse<String> answer(long id, String token, String answer) throws Exception {
		return send("PATCH", answerPath(id), token, "{\"answer\":\"" + answer + "\"}");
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
