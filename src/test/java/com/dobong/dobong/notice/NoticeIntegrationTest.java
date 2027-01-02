package com.dobong.dobong.notice;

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

// 참가자의 공지사항 목록·상세 보기 테스트. 실행 전에 로컬 DB가 켜져 있어야 한다
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class NoticeIntegrationTest {

	private static final Pattern TOKEN = Pattern.compile("\"token\"\\s*:\\s*\"([^\"]+)\"");

	@Value("${local.server.port}")
	private int port;

	@Autowired
	private JdbcTemplate jdbc;

	private final HttpClient http = HttpClient.newHttpClient();
	private String phone;
	// 테스트마다 다른 글자. 이 테스트가 만든 공지만 찾고 지운다
	private String oldTitle;
	private String newTitle;
	private String content;
	private Long oldId;

	@BeforeEach
	void setUp() {
		int n = ThreadLocalRandom.current().nextInt(1_000_000, 10_000_000);
		phone = "0107" + n;
		oldTitle = "먼저 쓴 공지 " + n;
		newTitle = "나중에 쓴 공지 " + n;
		content = "테스트 내용 " + n;
		oldId = insertNotice(oldTitle);
		insertNotice(newTitle);
	}

	@AfterEach
	void cleanUp() {
		jdbc.update("DELETE FROM notices WHERE content = ?", content);
		jdbc.update("DELETE FROM users WHERE phone = ?", phone);
	}

	@Test
	@DisplayName("공지 목록이 최신순으로 나온다")
	void newestFirst() throws Exception {
		HttpResponse<String> response = get("/api/notices", signup());

		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(response.body()).contains(oldTitle, newTitle);
		assertThat(response.body().indexOf(newTitle)).isLessThan(response.body().indexOf(oldTitle));
	}

	@Test
	@DisplayName("목록에는 id, 제목, 작성 시각만 나오고 내용은 안 나온다")
	void contentIsNotIncluded() throws Exception {
		HttpResponse<String> response = get("/api/notices", signup());

		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(response.body()).contains(
				"{\"id\":" + oldId + ",\"title\":\"" + oldTitle + "\",\"createdAt\":\"");
		assertThat(response.body()).doesNotContain(content, "\"content\"", "\"updatedAt\"");
	}

	@Test
	@DisplayName("로그인하지 않아도 목록이 보인다")
	void listWithoutLogin() throws Exception {
		HttpResponse<String> response = get("/api/notices", null);

		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(response.body()).contains(oldTitle, newTitle);
	}

	@Test
	@DisplayName("공지 상세에는 제목과 내용이 모두 나온다")
	void detail() throws Exception {
		HttpResponse<String> response = get("/api/notices/" + oldId, signup());

		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(response.body()).contains(
				"\"id\":" + oldId,
				"\"title\":\"" + oldTitle + "\"",
				"\"content\":\"" + content + "\"",
				"\"createdAt\":\"",
				"\"updatedAt\":\"");
		assertThat(response.body()).doesNotContain(newTitle);
	}

	@Test
	@DisplayName("없는 공지를 열면 404")
	void detailNotFound() throws Exception {
		HttpResponse<String> response = get("/api/notices/" + Long.MAX_VALUE, signup());

		assertThat(response.statusCode()).isEqualTo(404);
		assertThat(response.body()).contains("NOTICE_NOT_FOUND");
	}

	@Test
	@DisplayName("로그인하지 않아도 상세가 보인다")
	void detailWithoutLogin() throws Exception {
		HttpResponse<String> response = get("/api/notices/" + oldId, null);

		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(response.body()).contains(oldTitle, content);
	}

	// 공지 한 건을 DB에 바로 넣고 id 받기
	private Long insertNotice(String title) {
		return jdbc.queryForObject(
				"INSERT INTO notices (title, content) VALUES (?, ?) RETURNING id", Long.class, title, content);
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
