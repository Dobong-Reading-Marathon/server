package com.dobong.dobong.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * 실제 서버를 띄우고 HTTP로 회원가입을 확인. 로컬 DB가 필요 (docker compose up -d).
 * 테스트가 만든 회원은 끝나고 지움.
 */
// 가입 요청이 많은 테스트라 IP 가입 한도를 넉넉히 (다른 통합 테스트와 한도를 같이 쓰지 않게 따로 띄움)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = "app.signup.ip-limit=1000")
class SignupIntegrationTest {

	private static final String PASSWORD = "reading2027!";

	@Value("${local.server.port}")
	private int port;

	@Autowired
	private JdbcTemplate jdbc;

	private final HttpClient http = HttpClient.newHttpClient();
	private String phone;
	private String loginId;

	@BeforeEach
	void setUp() {
		// 실제 번호와 겹치지 않게 테스트마다 무작위 번호. 아이디는 번호로 만듦
		phone = "0109" + String.format("%07d", ThreadLocalRandom.current().nextInt(10_000_000));
		loginId = "t" + phone;
	}

	@AfterEach
	void cleanUp() {
		jdbc.update("DELETE FROM users WHERE phone = ? OR login_id = ?", phone, loginId);
	}

	@Test
	@DisplayName("가입하면 201, 응답에 전화번호가 없고 DB에는 원문 비밀번호가 없다")
	void signup() throws Exception {
		HttpResponse<String> res = signup(body("홍길동", phone, PASSWORD, true));

		assertThat(res.statusCode()).isEqualTo(201);
		assertThat(res.body()).contains("\"name\":\"홍길동\"").contains("\"loginId\":\"" + loginId + "\"")
				.doesNotContain("\"phone\"").doesNotContain(PASSWORD);
		// F-0102: 가입 직후 바로 로그인된 상태 (토큰, 내 정보)
		assertThat(res.body()).contains("\"token\"").contains("\"user\"");

		String hash = jdbc.queryForObject("SELECT password_hash FROM users WHERE phone = ?", String.class, phone);
		assertThat(hash).startsWith("$2").doesNotContain(PASSWORD);
	}

	@Test
	@DisplayName("하이픈만 다른 같은 번호로 다시 가입하면 409")
	void duplicateWithHyphens() throws Exception {
		assertThat(signup(body("홍길동", phone, PASSWORD, true)).statusCode()).isEqualTo(201);

		// 아이디는 다르게 (아이디가 겹치면 아이디 오류가 먼저 나옴)
		String hyphenated = phone.substring(0, 3) + "-" + phone.substring(3, 7) + "-" + phone.substring(7);
		HttpResponse<String> res = signup(bodyWithLoginId(loginId + "b", hyphenated, PASSWORD));

		assertThat(res.statusCode()).isEqualTo(409);
		assertThat(res.body()).contains("PHONE_ALREADY_REGISTERED");
	}

	@Test
	@DisplayName("다른 번호여도 같은 아이디(대소문자만 다름)로 가입하면 409 LOGIN_ID_TAKEN")
	void duplicateLoginId() throws Exception {
		assertThat(signup(body("홍길동", phone, PASSWORD, true)).statusCode()).isEqualTo(201);

		String otherPhone = "0108" + phone.substring(4);
		try {
			HttpResponse<String> res = signup(bodyWithLoginId(loginId.toUpperCase(), otherPhone, PASSWORD));
			assertThat(res.statusCode()).isEqualTo(409);
			assertThat(res.body()).contains("LOGIN_ID_TAKEN");
		} finally {
			jdbc.update("DELETE FROM users WHERE phone = ?", otherPhone);
		}
	}

	@Test
	@DisplayName("대문자 아이디는 소문자로 저장된다")
	void loginIdLowercased() throws Exception {
		assertThat(signup(bodyWithLoginId(loginId.toUpperCase(), phone, PASSWORD)).statusCode()).isEqualTo(201);

		String saved = jdbc.queryForObject("SELECT login_id FROM users WHERE phone = ?", String.class, phone);
		assertThat(saved).isEqualTo(loginId);
	}

	@Test
	@DisplayName("규칙에 맞지 않거나 사칭할 수 있는 아이디는 400 INVALID_LOGIN_ID, 회원이 만들어지지 않는다")
	void invalidLoginId() throws Exception {
		// 자세한 규칙은 LoginIdsTest. 여기서는 형식 위반과 금지 아이디 하나씩
		for (String bad : new String[] {"1abc", "admin"}) {
			HttpResponse<String> res = signup(bodyWithLoginId(bad, phone, PASSWORD));
			assertThat(res.statusCode()).as(bad).isEqualTo(400);
			assertThat(res.body()).as(bad).contains("INVALID_LOGIN_ID");
		}
		Integer count = jdbc.queryForObject("SELECT count(*) FROM users WHERE phone = ?", Integer.class, phone);
		assertThat(count).isZero();
	}

	@Test
	@DisplayName("특수문자가 없는 비밀번호는 400 INVALID_PASSWORD")
	void passwordRules() throws Exception {
		assertThat(signup(body("홍길동", phone, "reading2027", true)).body()).contains("INVALID_PASSWORD");
	}

	@Test
	@DisplayName("개인정보에 동의하지 않으면 400이고 회원이 만들어지지 않는다")
	void privacyNotAgreed() throws Exception {
		HttpResponse<String> res = signup(body("홍길동", phone, PASSWORD, false));

		assertThat(res.statusCode()).isEqualTo(400);
		assertThat(res.body()).contains("INVALID_INPUT").contains("privacyAgreed");
		Integer count = jdbc.queryForObject("SELECT count(*) FROM users WHERE phone = ?", Integer.class, phone);
		assertThat(count).isZero();
	}

	@Test
	@DisplayName("독서 독려 알림에 동의하면 DB에 동의 시각이 저장되고, 안 보내면 비어 있다")
	void reminderAgreedAt() throws Exception {
		assertThat(signup(bodyWithReminder(phone, true)).statusCode()).isEqualTo(201);
		assertThat(reminderAgreedAt(phone)).isNotNull();

		jdbc.update("DELETE FROM users WHERE phone = ?", phone);
		assertThat(signup(body("홍길동", phone, PASSWORD, true)).statusCode()).isEqualTo(201);
		assertThat(reminderAgreedAt(phone)).isNull();
	}

	@Test
	@DisplayName("오류 응답에 보낸 비밀번호가 되돌아오지 않는다")
	void errorDoesNotEchoPassword() throws Exception {
		HttpResponse<String> res = signup(body("", phone, "secretpw99", true));

		assertThat(res.statusCode()).isEqualTo(400);
		assertThat(res.body()).doesNotContain("secretpw99");
	}

	// 아이디는 "t" + 전화번호
	private static String body(String name, String phone, String password, boolean agreed) {
		return """
				{"loginId":"t%s","name":"%s","phone":"%s","password":"%s","privacyAgreed":%s,"consentFormVersion":3,"loanMemberNo":"12345678901234","adultConfirmed":true}"""
				.formatted(phone, name, phone, password, agreed);
	}

	private static String bodyWithLoginId(String loginId, String phone, String password) {
		return """
				{"loginId":"%s","name":"홍길동","phone":"%s","password":"%s","privacyAgreed":true,"consentFormVersion":3,"loanMemberNo":"12345678901234","adultConfirmed":true}"""
				.formatted(loginId, phone, password);
	}

	private static String bodyWithReminder(String phone, boolean reminder) {
		return """
				{"loginId":"t%s","name":"홍길동","phone":"%s","password":"%s","privacyAgreed":true,"consentFormVersion":3,"loanMemberNo":"12345678901234","adultConfirmed":true,"reminderAgreed":%s}"""
				.formatted(phone, phone, PASSWORD, reminder);
	}

	private Object reminderAgreedAt(String phone) {
		return jdbc.queryForObject("SELECT reminder_agreed_at FROM users WHERE phone = ?", Object.class, phone);
	}

	private HttpResponse<String> signup(String json) throws Exception {
		HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/auth/signup"))
				.header("Content-Type", "application/json")
				.POST(HttpRequest.BodyPublishers.ofString(json))
				.build();
		return http.send(request, HttpResponse.BodyHandlers.ofString());
	}
}
