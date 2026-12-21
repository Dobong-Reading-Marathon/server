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
 * - 일반 관리자를 SQL로 만들고, 2090년 회차(진행 전)·2089년 회차(이미 끝남)를 쓴 뒤
 *   끝나면 참가 → 코스 → 회차 → 회원 → 관리자 순서로 지움
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class AdminRoundIntegrationTest {

	private static final int YEAR = 2090;
	private static final int ENDED_YEAR = 2089;
	private static final String PASSWORD = "round-admin-2027!";
	private static final Pattern TOKEN = Pattern.compile("\"token\"\\s*:\\s*\"([^\"]+)\"");
	private static final Pattern ID = Pattern.compile("^\\{\\s*\"id\"\\s*:\\s*(\\d+)");

	@Value("${local.server.port}")
	private int port;

	@Autowired
	private JdbcTemplate jdbc;

	private final HttpClient http = HttpClient.newHttpClient();
	private String loginId;
	private String phone;

	@BeforeEach
	void setUp() {
		int n = ThreadLocalRandom.current().nextInt(100_000, 1_000_000);
		loginId = "rounds" + n;
		phone = "0108" + n + "1";
		cleanUp();
		jdbc.update("INSERT INTO admins (login_id, password_hash, name, role) VALUES (?, ?, '일반관리자', 'STAFF')",
				loginId, new BCryptPasswordEncoder().encode(PASSWORD));
	}

	@AfterEach
	void cleanUp() {
		String rounds = "SELECT id FROM rounds WHERE year IN (" + YEAR + ", " + ENDED_YEAR + ")";
		jdbc.update("DELETE FROM enrollments WHERE round_id IN (" + rounds + ")");
		jdbc.update("DELETE FROM courses WHERE round_id IN (" + rounds + ")");
		jdbc.update("DELETE FROM rounds WHERE id IN (" + rounds + ")");
		jdbc.update("DELETE FROM users WHERE phone = ?", phone);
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
		assertThat(jdbc.queryForObject("SELECT award_text FROM rounds WHERE year = ?", String.class, YEAR)).isNull();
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

	@Test
	@DisplayName("코스 추가(맨 뒤) → 신청자 있으면 기준 수정 200·가족 변경 409·삭제 409 → 신청자 없는 코스 삭제 204 → 마지막 코스 409 → 기간 수정 200")
	void editCourses() throws Exception {
		String token = adminToken();
		long roundId = id(send("POST", "/api/admin/rounds", token, round("2090-06-30", """
				[{"name":"풀코스","targetPages":0,"targetBooks":140,"targetReviews":30}]""")).body());
		long full = jdbc.queryForObject("SELECT id FROM courses WHERE round_id = ?", Long.class, roundId);

		HttpResponse<String> added = send("POST", "/api/admin/rounds/" + roundId + "/courses", token, """
				{"name":" 하프코스 ","targetPages":0,"targetBooks":70,"targetReviews":20}""");
		assertThat(added.statusCode()).isEqualTo(201);
		assertThat(added.body()).contains("\"name\":\"하프코스\"").contains("\"sortOrder\":2")
				.contains("\"enrollmentCount\":0");
		long half = id(added.body());
		assertThat(send("POST", "/api/admin/rounds/" + roundId + "/courses", token, """
				{"name":"하프코스","targetPages":0,"targetBooks":1,"targetReviews":1}""").body())
				.contains("DUPLICATE_COURSE_NAME");

		// 풀코스에 신청자 1명
		Long userId = jdbc.queryForObject("""
				INSERT INTO users (login_id, name, phone, password_hash, privacy_agreed_at, privacy_agreed_version)
				VALUES (?, '코스수정시험', ?, 'x', now(), 1) RETURNING id""", Long.class, "u" + phone, phone);
		jdbc.update("INSERT INTO enrollments (user_id, round_id, course_id) VALUES (?, ?, ?)", userId, roundId, full);

		HttpResponse<String> updated = send("PUT", "/api/admin/courses/" + full, token, """
				{"name":"풀코스(42km)","family":false,"targetPages":0,"targetBooks":120,"targetReviews":25,"sortOrder":1}""");
		assertThat(updated.statusCode()).isEqualTo(200);
		assertThat(updated.body()).contains("\"targetBooks\":120").contains("\"enrollmentCount\":1")
				.doesNotContain(phone).doesNotContain("코스수정시험");

		HttpResponse<String> family = send("PUT", "/api/admin/courses/" + full, token, """
				{"name":"풀코스(42km)","family":true,"targetPages":0,"targetBooks":120,"targetReviews":25,"sortOrder":1}""");
		assertThat(family.statusCode()).isEqualTo(409);
		assertThat(family.body()).contains("COURSE_FAMILY_LOCKED");

		HttpResponse<String> inUse = send("DELETE", "/api/admin/courses/" + full, token, null);
		assertThat(inUse.statusCode()).isEqualTo(409);
		assertThat(inUse.body()).contains("COURSE_IN_USE");

		HttpResponse<String> detail = send("GET", "/api/admin/rounds/" + roundId, token, null);
		assertThat(detail.body()).contains("\"ended\":false").contains("\"enrollmentCount\":1");

		assertThat(send("DELETE", "/api/admin/courses/" + half, token, null).statusCode()).isEqualTo(204);

		// 신청자를 빼면 풀코스가 마지막 코스라 삭제 불가
		jdbc.update("DELETE FROM enrollments WHERE user_id = ?", userId);
		HttpResponse<String> last = send("DELETE", "/api/admin/courses/" + full, token, null);
		assertThat(last.statusCode()).isEqualTo(409);
		assertThat(last.body()).contains("LAST_COURSE");

		HttpResponse<String> period = send("PUT", "/api/admin/rounds/" + roundId, token, """
				{"startDate":"2090-01-04","endDate":"2090-11-30","applyStart":"2090-03-02","applyEnd":"2090-07-31",
				 "awardText":" 우수 서평자: 상장\\r\\n완주자: 인증서 "}""");
		assertThat(period.statusCode()).isEqualTo(200);
		assertThat(period.body()).contains("\"applyEnd\":\"2090-07-31\"").contains("\"year\":2090")
				.contains("\"awardText\":\"우수 서평자: 상장\\n완주자: 인증서\"");
		assertThat(jdbc.queryForObject("SELECT award_text FROM rounds WHERE id = ?", String.class, roundId))
				.isEqualTo("우수 서평자: 상장\n완주자: 인증서");
		HttpResponse<String> html = send("PUT", "/api/admin/rounds/" + roundId, token, """
				{"startDate":"2090-01-04","endDate":"2090-11-30","applyStart":"2090-03-02","applyEnd":"2090-07-31",
				 "awardText":"<b>상장</b>"}""");
		assertThat(html.statusCode()).isEqualTo(400);
		assertThat(jdbc.queryForObject("SELECT award_text FROM rounds WHERE id = ?", String.class, roundId))
				.isEqualTo("우수 서평자: 상장\n완주자: 인증서");
		assertThat(send("PUT", "/api/admin/rounds/" + roundId, token, """
				{"startDate":"2090-01-04","endDate":"2090-11-30","applyStart":"2090-03-02","applyEnd":"2090-12-31"}""")
				.body()).contains("INVALID_DATES");
	}

	@Test
	@DisplayName("끝난 회차는 기간 수정·코스 추가·수정·삭제 모두 409 ROUND_ENDED, 없는 코스 404")
	void endedRoundIsLocked() throws Exception {
		String token = adminToken();
		Long roundId = jdbc.queryForObject("""
				INSERT INTO rounds (round_no, year, start_date, end_date, apply_start, apply_end)
				VALUES (1, ?, '2020-01-02', '2020-11-30', '2020-03-02', '2020-06-30') RETURNING id""", Long.class, ENDED_YEAR);
		Long courseId = jdbc.queryForObject("""
				INSERT INTO courses (round_id, name, is_family, target_pages, target_books, target_reviews, sort_order)
				VALUES (?, '걷기코스', FALSE, 0, 20, 5, 1) RETURNING id""", Long.class, roundId);
		jdbc.update("""
				INSERT INTO courses (round_id, name, is_family, target_pages, target_books, target_reviews, sort_order)
				VALUES (?, '단축코스', FALSE, 0, 40, 10, 2)""", roundId);

		assertThat(send("GET", "/api/admin/rounds/" + roundId, token, null).body()).contains("\"ended\":true");
		assertThat(send("PUT", "/api/admin/rounds/" + roundId, token, """
				{"startDate":"2020-01-02","endDate":"2020-12-31","applyStart":"2020-03-02","applyEnd":"2020-06-30"}""")
				.body()).contains("ROUND_ENDED");
		assertThat(send("POST", "/api/admin/rounds/" + roundId + "/courses", token, """
				{"name":"하프코스","targetPages":0,"targetBooks":70,"targetReviews":20}""").body()).contains("ROUND_ENDED");
		HttpResponse<String> update = send("PUT", "/api/admin/courses/" + courseId, token, """
				{"name":"걷기코스","family":false,"targetPages":0,"targetBooks":10,"targetReviews":5,"sortOrder":1}""");
		assertThat(update.statusCode()).isEqualTo(409);
		assertThat(update.body()).contains("ROUND_ENDED");
		assertThat(send("DELETE", "/api/admin/courses/" + courseId, token, null).statusCode()).isEqualTo(409);
		assertThat(jdbc.queryForObject("SELECT target_books FROM courses WHERE id = ?", Integer.class, courseId))
				.isEqualTo(20);

		assertThat(send("DELETE", "/api/admin/courses/999999999", token, null).statusCode()).isEqualTo(404);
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
