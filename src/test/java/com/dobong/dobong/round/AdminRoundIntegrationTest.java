package com.dobong.dobong.round;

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
 * [F-0806] 회차 관리를 HTTP로 확인. 로컬 DB 필요
 * - 일반 관리자를 SQL로 만들고, 2090년 회차를 만든 뒤 끝나면 코스 → 회차 → 관리자 순서로 지움
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class AdminRoundIntegrationTest {

	private static final int YEAR = 2090;
	private static final String PASSWORD = "round-admin-2027!";
	private static final Pattern TOKEN = Pattern.compile("\"token\"\\s*:\\s*\"([^\"]+)\"");
	private static final Pattern ID = Pattern.compile("^\\{\\s*\"id\"\\s*:\\s*(\\d+)");

	@Value("${local.server.port}")
	private int port;

	@Autowired
	private JdbcTemplate jdbc;

	private final HttpClient http = HttpClient.newHttpClient();
	private String loginId;

	@BeforeEach
	void setUp() {
		loginId = "rounds" + ThreadLocalRandom.current().nextInt(100_000, 1_000_000);
		cleanUp();
		jdbc.update("INSERT INTO admins (login_id, password_hash, name, role) VALUES (?, ?, '일반관리자', 'STAFF')",
				loginId, new BCryptPasswordEncoder().encode(PASSWORD));
	}

	@AfterEach
	void cleanUp() {
		jdbc.update("DELETE FROM courses WHERE round_id IN (SELECT id FROM rounds WHERE year = ?)", YEAR);
		jdbc.update("DELETE FROM rounds WHERE year = ?", YEAR);
		jdbc.update("DELETE FROM admins WHERE login_id = ?", loginId);
	}

	@Test
	@DisplayName("일반 관리자: 새 회차 저장 201(코스 순서·공백 제거·쪽수 0) → 목록에 보임 → 상세 → 같은 연도 409")
	void createAndList() throws Exception {
		String token = adminToken();

		HttpResponse<String> created = send("POST", "/api/admin/rounds", token, round("2090-06-30", """
				[{"name":" 풀코스 ","targetPages":0,"targetBooks":140,"targetReviews":30},
				 {"name":"걷기코스","family":false,"targetPages":0,"targetBooks":20,"targetReviews":5}]"""));
		assertThat(created.statusCode()).isEqualTo(201);
		assertThat(created.body()).contains("\"year\":2090").contains("\"roundNo\":1")
				.contains("\"applyStart\":\"2090-03-02\"").contains("\"name\":\"풀코스\"")
				.contains("\"targetPages\":0");
		assertThat(created.body().indexOf("풀코스")).isLessThan(created.body().indexOf("걷기코스"));
		long roundId = id(created.body());

		HttpResponse<String> list = send("GET", "/api/admin/rounds", token, null);
		assertThat(list.statusCode()).isEqualTo(200);
		assertThat(list.body()).contains("\"id\":" + roundId).contains("\"current\":");

		HttpResponse<String> detail = send("GET", "/api/admin/rounds/" + roundId, token, null);
		assertThat(detail.statusCode()).isEqualTo(200);
		assertThat(detail.body()).contains("걷기코스");

		HttpResponse<String> dup = send("POST", "/api/admin/rounds", token, round("2090-06-30", """
				[{"name":"풀코스","targetPages":0,"targetBooks":140,"targetReviews":30}]"""));
		assertThat(dup.statusCode()).isEqualTo(409);
		assertThat(dup.body()).contains("ROUND_DUPLICATE");
	}

	@Test
	@DisplayName("날짜 400, 코스 없음·이름 <b>·음수 400, 코스 이름 중복 400이면 회차도 저장 안 됨, 없는 회차 404, 토큰 401")
	void errors() throws Exception {
		String token = adminToken();
		String oneCourse = """
				[{"name":"풀코스","targetPages":0,"targetBooks":140,"targetReviews":30}]""";

		HttpResponse<String> late = send("POST", "/api/admin/rounds", token, round("2090-12-31", oneCourse));
		assertThat(late.statusCode()).isEqualTo(400);
		assertThat(late.body()).contains("INVALID_DATES");

		assertThat(send("POST", "/api/admin/rounds", token, round("2090-06-30", "[]")).statusCode()).isEqualTo(400);
		assertThat(send("POST", "/api/admin/rounds", token, round("2090-06-30", """
				[{"name":"<b>코스</b>","targetPages":0,"targetBooks":1,"targetReviews":1}]""")).statusCode())
				.isEqualTo(400);
		assertThat(send("POST", "/api/admin/rounds", token, round("2090-06-30", """
				[{"name":"코스","targetPages":-1,"targetBooks":1,"targetReviews":1}]""")).statusCode())
				.isEqualTo(400);

		HttpResponse<String> dupName = send("POST", "/api/admin/rounds", token, round("2090-06-30", """
				[{"name":"풀코스","targetPages":0,"targetBooks":140,"targetReviews":30},
				 {"name":"풀코스","targetPages":0,"targetBooks":70,"targetReviews":20}]"""));
		assertThat(dupName.statusCode()).isEqualTo(400);
		assertThat(dupName.body()).contains("DUPLICATE_COURSE_NAME");
		assertThat(jdbc.queryForObject("SELECT count(*) FROM rounds WHERE year = ?", Integer.class, YEAR)).isZero();

		assertThat(send("GET", "/api/admin/rounds/999999999", token, null).statusCode()).isEqualTo(404);
		assertThat(send("GET", "/api/admin/rounds", null, null).statusCode()).isEqualTo(401);
		assertThat(send("GET", "/api/admin/rounds", "not-a-token", null).statusCode()).isEqualTo(401);
	}

	// ------------------------------------------------------------

	private static String round(String applyEnd, String courses) {
		return """
				{"year":%d,"startDate":"2090-01-02","endDate":"2090-11-30","applyStart":"2090-03-02","applyEnd":"%s","courses":%s}"""
				.formatted(YEAR, applyEnd, courses);
	}

	private String adminToken() throws Exception {
		HttpResponse<String> res = send("POST", "/api/admin/auth/login", null, """
				{"loginId":"%s","password":"%s"}""".formatted(loginId, PASSWORD));
		assertThat(res.statusCode()).isEqualTo(200);
		Matcher m = TOKEN.matcher(res.body());
		assertThat(m.find()).isTrue();
		return m.group(1);
	}

	private static long id(String body) {
		Matcher m = ID.matcher(body);
		assertThat(m.find()).as(body).isTrue();
		return Long.parseLong(m.group(1));
	}

	private HttpResponse<String> send(String method, String path, String token, String body) throws Exception {
		HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
				.header("Content-Type", "application/json")
				.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
						: HttpRequest.BodyPublishers.ofString(body));
		if (token != null) {
			b.header("Authorization", "Bearer " + token);
		}
		return http.send(b.build(), HttpResponse.BodyHandlers.ofString());
	}
}
