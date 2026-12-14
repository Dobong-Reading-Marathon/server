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
 * 아이디 찾기를 HTTP로 확인. 로컬 DB 필요.
 * 회원은 SQL로 직접 넣어서 가입 IP 한도를 쓰지 않음
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class LoginIdFindIntegrationTest {

	@Value("${local.server.port}")
	private int port;

	@Autowired
	private JdbcTemplate jdbc;

	private final HttpClient http = HttpClient.newHttpClient();
	private String phone;

	@BeforeEach
	void setUp() {
		phone = "0107" + String.format("%07d", ThreadLocalRandom.current().nextInt(10_000_000));
		jdbc.update("""
				INSERT INTO users (login_id, name, phone, password_hash, privacy_agreed_at, privacy_agreed_version)
				VALUES (?, '홍길동', ?, 'x', now(), 1)""", "f" + phone, phone);
	}

	@AfterEach
	void cleanUp() {
		jdbc.update("DELETE FROM users WHERE phone = ?", phone);
	}

	@Test
	@DisplayName("로그인 없이 200, 가운데가 가려지고 아이디 전체와 개인정보는 응답에 없다")
	void found() throws Exception {
		HttpResponse<String> res = find("홍길동", phone);

		assertThat(res.statusCode()).isEqualTo(200);
		// 아이디는 f + 전화번호 11자리 = 12자 → 앞 4자 + * 4개 + 뒤 4자
		String loginId = "f" + phone;
		String expected = loginId.substring(0, 4) + "****" + loginId.substring(8);
		assertThat(res.body()).contains("\"maskedLoginId\":\"" + expected + "\"")
				.doesNotContain("f" + phone).doesNotContain(phone).doesNotContain("홍길동");
	}

	@Test
	@DisplayName("이름이 틀리면 404 LOGIN_ID_NOT_FOUND")
	void wrongName() throws Exception {
		HttpResponse<String> res = find("홍길순", phone);

		assertThat(res.statusCode()).isEqualTo(404);
		assertThat(res.body()).contains("LOGIN_ID_NOT_FOUND");
	}

	@Test
	@DisplayName("빈 값은 400 INVALID_INPUT")
	void blank() throws Exception {
		assertThat(find("", phone).statusCode()).isEqualTo(400);
	}

	private HttpResponse<String> find(String name, String phone) throws Exception {
		HttpRequest req = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/auth/login-id/find"))
				.header("Content-Type", "application/json")
				.POST(HttpRequest.BodyPublishers.ofString("""
						{"name":"%s","phone":"%s"}""".formatted(name, phone)))
				.build();
		return http.send(req, HttpResponse.BodyHandlers.ofString());
	}
}
