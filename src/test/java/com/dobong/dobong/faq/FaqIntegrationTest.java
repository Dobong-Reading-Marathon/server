package com.dobong.dobong.faq;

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

// 실제 서버를 띄우고 HTTP로 참가자의 자주 묻는 질문 목록 보기를 확인한다
// 실행 전에 로컬 DB가 켜져 있어야 한다. 테스트가 만든 FAQ와 회원은 끝나고 지운다
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class FaqIntegrationTest {

	private static final Pattern TOKEN = Pattern.compile("\"token\"\\s*:\\s*\"([^\"]+)\"");

	@Value("${local.server.port}")
	private int port;

	@Autowired
	private JdbcTemplate jdbc;

	private final HttpClient http = HttpClient.newHttpClient();
	private String phone;

	// 테스트마다 다른 글자. 이 테스트가 만든 FAQ만 찾고 지우려고 쓴다
	private String courseQuestion;
	private String etcQuestion;
	private String answer;

	@BeforeEach
	void setUp() {
		int n = ThreadLocalRandom.current().nextInt(1_000_000, 10_000_000);
		phone = "0107" + n;
		courseQuestion = "코스 질문 " + n;
		etcQuestion = "기타 질문 " + n;
		answer = "테스트 답변 " + n;

		// 코스 FAQ를 먼저, 기타 FAQ를 나중에 등록
		insertFaq("COURSE", courseQuestion);
		insertFaq("ETC", etcQuestion);
	}

	@AfterEach
	void cleanUp() {
		jdbc.update("DELETE FROM faqs WHERE answer = ?", answer);
		jdbc.update("DELETE FROM users WHERE phone = ?", phone);
	}

	@Test
	@DisplayName("파트를 안 보내면 전체 FAQ가 최신순으로 나온다")
	void getAll() throws Exception {
		HttpResponse<String> response = get("/api/faqs", signup());

		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(response.body()).contains(courseQuestion, etcQuestion, answer);
		// 나중에 등록한 기타 FAQ가 더 앞에 나온다
		assertThat(response.body().indexOf(etcQuestion)).isLessThan(response.body().indexOf(courseQuestion));
	}

	@Test
	@DisplayName("파트를 보내면 그 파트의 FAQ만 나온다")
	void getByCategory() throws Exception {
		HttpResponse<String> response = get("/api/faqs?category=COURSE", signup());

		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(response.body()).contains(courseQuestion);
		assertThat(response.body()).doesNotContain(etcQuestion);
	}

	@Test
	@DisplayName("정해진 값이 아닌 파트를 보내면 400")
	void wrongCategoryIsRejected() throws Exception {
		assertThat(get("/api/faqs?category=WRONG", signup()).statusCode()).isEqualTo(400);
	}

	@Test
	@DisplayName("로그인하지 않았으면 401")
	void loginIsRequired() throws Exception {
		assertThat(get("/api/faqs", null).statusCode()).isEqualTo(401);
	}

	// FAQ 한 건을 DB에 바로 넣기
	private void insertFaq(String category, String question) {
		jdbc.update("""
				INSERT INTO faqs (category, question, answer, created_at, updated_at)
				VALUES (?, ?, ?, now(), now())""", category, question, answer);
	}

	// 테스트용 참가자로 가입하고 토큰 받기
	private String signup() throws Exception {
		String json = """
				{"loginId":"t%1$s","name":"홍길동","phone":"%1$s","password":"reading2027!","privacyAgreed":true,"consentFormVersion":3,"loanMemberNo":"12345678901234","adultConfirmed":true}""".formatted(phone);
		HttpRequest request = HttpRequest.newBuilder(uri("/api/auth/signup"))
				.header("Content-Type", "application/json")
				.POST(HttpRequest.BodyPublishers.ofString(json))
				.build();
		HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());

		assertThat(response.statusCode()).isBetween(200, 201);
		Matcher m = TOKEN.matcher(response.body());
		assertThat(m.find()).as("응답에 token이 있어야 함").isTrue();
		return m.group(1);
	}

	private HttpResponse<String> get(String path, String token) throws Exception {
		HttpRequest.Builder b = HttpRequest.newBuilder(uri(path)).GET();
		if (token != null) {
			b.header("Authorization", "Bearer " + token);
		}
		return http.send(b.build(), HttpResponse.BodyHandlers.ofString());
	}

	private URI uri(String path) {
		return URI.create("http://localhost:" + port + path);
	}
}