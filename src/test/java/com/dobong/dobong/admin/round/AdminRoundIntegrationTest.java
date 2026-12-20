package com.dobong.dobong.admin.round;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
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
 * 관리자 회차·코스 관리(F-0806)를 HTTP로 확인. 로컬 DB 필요 (docker compose up -d).
 * 일반 관리자(STAFF)를 SQL로 만들어 사용. 회차는 2988년, 회차 번호는 무작위. 끝나면 이 테스트가 만든 행을 모두 지움
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class AdminRoundIntegrationTest {

	private static final int YEAR = 2988;
	private static final String PASSWORD = "round-pass-2027!";
	private static final Pattern TOKEN = Pattern.compile("\"token\"\\s*:\\s*\"([^\"]+)\"");
	private static final Pattern ID = Pattern.compile("\"id\"\\s*:\\s*(\\d+)");

	@Value("${local.server.port}")
	private int port;

	@Autowired
	private JdbcTemplate jdbc;

	private final HttpClient http = HttpClient.newHttpClient();
	private String loginId;
	private String phone;
	private int roundNo;
	private String token;

	@BeforeEach
	void setUp() throws Exception {
		int n = ThreadLocalRandom.current().nextInt(1_000_000);
		loginId = "round" + n;
		phone = "0105%07d".formatted(n);
		roundNo = ThreadLocalRandom.current().nextInt(1, 900);
		jdbc.update("INSERT INTO admins (login_id, password_hash, name) VALUES (?, ?, '사서')",
				loginId, new BCryptPasswordEncoder().encode(PASSWORD));
		token = match(TOKEN, post("/api/admin/auth/login", null, """
				{"loginId":"%s","password":"%s"}""".formatted(loginId, PASSWORD)).body());
	}

	@AfterEach
	void cleanUp() {
		String rounds = "SELECT id FROM rounds WHERE year = " + YEAR;
		jdbc.update("DELETE FROM enrollment_course_changes WHERE enrollment_id IN (SELECT id FROM enrollments WHERE round_id IN (" + rounds + "))");
		jdbc.update("DELETE FROM enrollments WHERE round_id IN (" + rounds + ")");
		jdbc.update("DELETE FROM users WHERE phone = ?", phone);
		jdbc.update("DELETE FROM courses WHERE round_id IN (" + rounds + ")");
		jdbc.update("DELETE FROM rounds WHERE year = ?", YEAR);
		jdbc.update("DELETE FROM admins WHERE login_id = ?", loginId);
	}

	@Test
	@DisplayName("일반 관리자가 회차 추가 → 목록·상세 → 수정. 같은 연도·회차 번호 409, 기간 앞뒤가 바뀌면 400")
	void roundCrud() throws Exception {
		HttpResponse<String> created = post("/api/admin/rounds", token, roundJson(roundNo, "2988-01-05", "2988-11-30",
				"2988-02-02", "2988-06-30"));
		assertThat(created.statusCode()).isEqualTo(201);
		assertThat(created.body()).contains("\"year\":2988").contains("\"courses\":[]").contains("\"enrollmentCount\":0");
		String roundId = match(ID, created.body());

		assertThat(post("/api/admin/rounds", token, roundJson(roundNo, "2988-01-05", "2988-11-30", null, null))
				.body()).contains("DUPLICATE_ROUND");
		HttpResponse<String> badPeriod = post("/api/admin/rounds", token,
				roundJson(roundNo + 1, "2988-11-30", "2988-01-05", null, null));
		assertThat(badPeriod.statusCode()).isEqualTo(400);
		assertThat(badPeriod.body()).contains("INVALID_PERIOD");
		assertThat(post("/api/admin/rounds", token, roundJson(roundNo + 1, "2988-01-05", "2988-11-30",
				"2988-06-30", "2988-02-02")).body()).contains("INVALID_APPLY_PERIOD");
		assertThat(post("/api/admin/rounds", token, """
				{"year":2988,"roundNo":0,"startDate":"2988-01-05","endDate":"2988-11-30"}""").statusCode()).isEqualTo(400);

		assertThat(get("/api/admin/rounds", token).body()).contains("\"id\":" + roundId);
		assertThat(get("/api/admin/rounds/" + roundId, token).statusCode()).isEqualTo(200);

		// 신청 기간을 비우면 null로 저장 (운영 기간 기준)
		HttpResponse<String> updated = put("/api/admin/rounds/" + roundId, token,
				roundJson(roundNo, "2988-01-10", "2988-12-15", null, null));
		assertThat(updated.statusCode()).isEqualTo(200);
		assertThat(updated.body()).contains("\"startDate\":\"2988-01-10\"").contains("\"applyStart\":null");
		assertThat(jdbc.queryForObject("SELECT end_date::text FROM rounds WHERE id = ?", String.class,
				Long.valueOf(roundId))).isEqualTo("2988-12-15");
	}

	@Test
	@DisplayName("코스 추가(순서 자동) → 기준 수정 → 이름 중복 409 → 신청 없는 코스·회차 삭제")
	void courseCrud() throws Exception {
		String roundId = createRound();

		HttpResponse<String> walk = post("/api/admin/rounds/" + roundId + "/courses", token, courseJson("걷기코스", 3500, 10, 3));
		assertThat(walk.statusCode()).isEqualTo(201);
		assertThat(walk.body()).contains("\"sortOrder\":1").contains("\"family\":false").contains("\"distanceKm\":3.5");
		String walkId = match(ID, walk.body());
		HttpResponse<String> full = post("/api/admin/rounds/" + roundId + "/courses", token, """
				{"name":"풀코스(가족)","family":true,"targetPages":42195,"targetBooks":120,"targetReviews":15}""");
		assertThat(full.body()).contains("\"sortOrder\":2").contains("\"family\":true");

		// 앞뒤 공백은 지우고 비교하므로 같은 이름
		assertThat(post("/api/admin/rounds/" + roundId + "/courses", token, courseJson("  걷기코스 ", 1, 1, 1))
				.body()).contains("DUPLICATE_COURSE_NAME");
		assertThat(post("/api/admin/rounds/" + roundId + "/courses", token, courseJson("새코스", 0, 1, 1))
				.statusCode()).isEqualTo(400);
		assertThat(put("/api/admin/courses/" + walkId, token, courseJson("풀코스(가족)", 3500, 10, 3))
				.statusCode()).isEqualTo(409);

		HttpResponse<String> updated = put("/api/admin/courses/" + walkId, token, courseJson("걷기코스", 4000, 12, 4));
		assertThat(updated.statusCode()).isEqualTo(200);
		assertThat(updated.body()).contains("\"targetPages\":4000").contains("\"sortOrder\":1");
		List<String> names = jdbc.queryForList(
				"SELECT name FROM courses WHERE round_id = ? ORDER BY sort_order", String.class, Long.valueOf(roundId));
		assertThat(names).containsExactly("걷기코스", "풀코스(가족)");

		assertThat(delete("/api/admin/courses/" + walkId, token).statusCode()).isEqualTo(204);
		assertThat(get("/api/admin/rounds/" + roundId, token).body()).doesNotContain("걷기코스");

		// 코스가 남아 있어도 신청이 없으면 회차 삭제 가능 (코스도 함께 삭제)
		assertThat(delete("/api/admin/rounds/" + roundId, token).statusCode()).isEqualTo(204);
		assertThat(get("/api/admin/rounds/" + roundId, token).statusCode()).isEqualTo(404);
		assertThat(jdbc.queryForObject("SELECT count(*) FROM courses WHERE round_id = ?", Integer.class,
				Long.valueOf(roundId))).isZero();
	}

	@Test
	@DisplayName("신청이 있는 회차·코스는 삭제 409, 코스 변경 이력이 있는 코스도 409. 기간·기준 수정은 가능")
	void inUse() throws Exception {
		String roundId = createRound();
		long half = Long.parseLong(match(ID, post("/api/admin/rounds/" + roundId + "/courses", token,
				courseJson("하프코스", 17500, 50, 10)).body()));
		long full = Long.parseLong(match(ID, post("/api/admin/rounds/" + roundId + "/courses", token,
				courseJson("풀코스(개인)", 42195, 120, 15)).body()));
		long walk = Long.parseLong(match(ID, post("/api/admin/rounds/" + roundId + "/courses", token,
				courseJson("걷기코스", 3500, 10, 3)).body()));

		// 하프코스로 신청했다가 풀코스로 바꾼 참가자 하나
		Long userId = jdbc.queryForObject("""
				INSERT INTO users (name, phone, login_id, password_hash, privacy_agreed_at, privacy_agreed_version)
				VALUES ('회차시험', ?, ?, 'x', now(), 1) RETURNING id""", Long.class, phone, "t" + phone);
		Long enrollmentId = jdbc.queryForObject(
				"INSERT INTO enrollments (user_id, round_id, course_id) VALUES (?, ?, ?) RETURNING id",
				Long.class, userId, Long.valueOf(roundId), full);
		jdbc.update("INSERT INTO enrollment_course_changes (enrollment_id, from_course_id, to_course_id) VALUES (?, ?, ?)",
				enrollmentId, half, full);

		HttpResponse<String> detail = get("/api/admin/rounds/" + roundId, token);
		assertThat(detail.body()).contains("\"enrollmentCount\":1");
		assertThat(get("/api/admin/rounds", token).body()).contains("\"id\":" + roundId);

		assertThat(delete("/api/admin/rounds/" + roundId, token).body()).contains("ROUND_IN_USE");
		assertThat(delete("/api/admin/courses/" + full, token).body()).contains("COURSE_IN_USE");
		assertThat(delete("/api/admin/courses/" + half, token).body()).contains("COURSE_IN_USE");
		assertThat(delete("/api/admin/courses/" + walk, token).statusCode()).isEqualTo(204);

		assertThat(put("/api/admin/courses/" + full, token, courseJson("풀코스(개인)", 40000, 100, 12))
				.body()).contains("\"enrollmentCount\":1").contains("\"targetPages\":40000");
		assertThat(put("/api/admin/rounds/" + roundId, token, roundJson(roundNo, "2988-02-01", "2988-11-30", null, null))
				.statusCode()).isEqualTo(200);
	}

	@Test
	@DisplayName("없는 회차·코스 404, 토큰 없음 401")
	void errors() throws Exception {
		assertThat(get("/api/admin/rounds/0", token).body()).contains("ROUND_NOT_FOUND");
		assertThat(put("/api/admin/courses/0", token, courseJson("코스", 1, 1, 1)).body()).contains("COURSE_NOT_FOUND");
		assertThat(delete("/api/admin/courses/0", token).statusCode()).isEqualTo(404);
		assertThat(post("/api/admin/rounds/0/courses", token, courseJson("코스", 1, 1, 1)).statusCode()).isEqualTo(404);
		assertThat(get("/api/admin/rounds", null).statusCode()).isEqualTo(401);
		assertThat(post("/api/admin/rounds", null, roundJson(roundNo, "2988-01-05", "2988-11-30", null, null))
				.statusCode()).isEqualTo(401);
	}

	// ------------------------------------------------------------ helpers

	private String createRound() throws Exception {
		HttpResponse<String> res = post("/api/admin/rounds", token,
				roundJson(roundNo, "2988-01-05", "2988-11-30", "2988-02-02", "2988-06-30"));
		assertThat(res.statusCode()).isEqualTo(201);
		return match(ID, res.body());
	}

	private static String roundJson(int no, String start, String end, String applyStart, String applyEnd) {
		return """
				{"year":%d,"roundNo":%d,"startDate":"%s","endDate":"%s","applyStart":%s,"applyEnd":%s}"""
				.formatted(YEAR, no, start, end, quote(applyStart), quote(applyEnd));
	}

	private static String courseJson(String name, int pages, int books, int reviews) {
		return """
				{"name":"%s","targetPages":%d,"targetBooks":%d,"targetReviews":%d}""".formatted(name, pages, books, reviews);
	}

	private static String quote(String value) {
		return value == null ? "null" : "\"" + value + "\"";
	}

	private HttpResponse<String> get(String path, String token) throws Exception {
		return send(HttpRequest.newBuilder(uri(path)).GET(), token);
	}

	private HttpResponse<String> post(String path, String token, String json) throws Exception {
		return send(HttpRequest.newBuilder(uri(path))
				.header("Content-Type", "application/json")
				.POST(HttpRequest.BodyPublishers.ofString(json)), token);
	}

	private HttpResponse<String> put(String path, String token, String json) throws Exception {
		return send(HttpRequest.newBuilder(uri(path))
				.header("Content-Type", "application/json")
				.PUT(HttpRequest.BodyPublishers.ofString(json)), token);
	}

	private HttpResponse<String> delete(String path, String token) throws Exception {
		return send(HttpRequest.newBuilder(uri(path)).DELETE(), token);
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

	private static String match(Pattern p, String body) {
		Matcher m = p.matcher(body);
		assertThat(m.find()).as("응답에 값이 있어야 함: " + p.pattern() + " / " + body).isTrue();
		return m.group(1);
	}
}
