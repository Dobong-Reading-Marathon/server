package com.dobong.dobong.enrollment;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * [F-0202] 코스 변경을 HTTP로 확인. 로컬 DB 필요 (현재 회차는 시연용 회차라 신청 기간)
 * 끝나면 이력 → 기록 → 참가 → 회원 순서로 지움
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class CourseChangeIntegrationTest {

	private static final String PASSWORD = "reading2027!";
	private static final Pattern TOKEN = Pattern.compile("\"token\"\\s*:\\s*\"([^\"]+)\"");
	private static final Pattern FIRST_COURSE_ID = Pattern.compile("\"courses\"\\s*:\\s*\\[\\s*\\{\\s*\"id\"\\s*:\\s*(\\d+)");
	private static final Pattern ENROLLMENT_ID = Pattern.compile("^\\{\\s*\"id\"\\s*:\\s*(\\d+)");

	@Value("${local.server.port}")
	private int port;

	@Autowired
	private JdbcTemplate jdbc;

	private final HttpClient http = HttpClient.newHttpClient();
	private final List<String> phones = new ArrayList<>();

	@AfterEach
	void cleanUp() {
		for (String phone : phones) {
			String mine = "SELECT e.id FROM enrollments e JOIN users u ON u.id = e.user_id WHERE u.phone = ?";
			jdbc.update("DELETE FROM enrollment_course_changes WHERE enrollment_id IN (" + mine + ")", phone);
			jdbc.update("DELETE FROM enrollments WHERE id IN (" + mine + ")", phone);
			jdbc.update("DELETE FROM users WHERE phone = ?", phone);
		}
	}

	@Test
	@DisplayName("같은 회차 다른 코스로 바꾸면 200, 현재 참가에 새 코스, 이력 한 줄. 같은 코스면 200이고 이력 그대로")
	void changeCourse() throws Exception {
		String token = signup();
		long firstCourse = currentCourseId();
		long enrollmentId = enroll(token, firstCourse);
		long secondCourse = otherCourseInSameRound(enrollmentId, firstCourse);

		HttpResponse<String> changed = change(token, enrollmentId, secondCourse);
		assertThat(changed.statusCode()).isEqualTo(200);
		assertThat(changed.body()).contains("\"id\":" + secondCourse).contains("\"id\":" + enrollmentId);
		assertThat(get("/api/enrollments/current", token).body()).contains("\"id\":" + secondCourse);
		assertThat(historyCount(enrollmentId)).isEqualTo(1);
		Long to = jdbc.queryForObject(
				"SELECT to_course_id FROM enrollment_course_changes WHERE enrollment_id = ?", Long.class, enrollmentId);
		assertThat(to).isEqualTo(secondCourse);

		assertThat(change(token, enrollmentId, secondCourse).statusCode()).isEqualTo(200);
		assertThat(historyCount(enrollmentId)).isEqualTo(1);

		// 다시 원래 코스로 (횟수 제한 없음)
		assertThat(change(token, enrollmentId, firstCourse).statusCode()).isEqualTo(200);
		assertThat(historyCount(enrollmentId)).isEqualTo(2);
	}

	@Test
	@DisplayName("남의 참가 404, 다른 회차 코스 400, 완주 확정 409, 코스 없으면 400, 로그인 없이 401")
	void errors() throws Exception {
		String owner = signup();
		long firstCourse = currentCourseId();
		long enrollmentId = enroll(owner, firstCourse);
		long secondCourse = otherCourseInSameRound(enrollmentId, firstCourse);
		String other = signup();

		HttpResponse<String> notMine = change(other, enrollmentId, secondCourse);
		assertThat(notMine.statusCode()).isEqualTo(404);
		assertThat(notMine.body()).contains("ENROLLMENT_NOT_FOUND");

		Long otherRoundCourse = jdbc.queryForObject("""
				SELECT id FROM courses WHERE round_id <> (SELECT round_id FROM enrollments WHERE id = ?)
				ORDER BY id LIMIT 1""", Long.class, enrollmentId);
		assertThat(change(owner, enrollmentId, otherRoundCourse).body()).contains("COURSE_NOT_IN_ROUND");

		assertThat(put("/api/enrollments/" + enrollmentId + "/course", owner, "{}").statusCode()).isEqualTo(400);
		assertThat(change(null, enrollmentId, secondCourse).statusCode()).isEqualTo(401);

		jdbc.update("UPDATE enrollments SET status = 'COMPLETED' WHERE id = ?", enrollmentId);
		HttpResponse<String> completed = change(owner, enrollmentId, secondCourse);
		assertThat(completed.statusCode()).isEqualTo(409);
		assertThat(completed.body()).contains("ENROLLMENT_COMPLETED");
		assertThat(historyCount(enrollmentId)).isZero();
	}

	// ------------------------------------------------------------ helpers

	private int historyCount(long enrollmentId) {
		return jdbc.queryForObject("SELECT count(*) FROM enrollment_course_changes WHERE enrollment_id = ?",
				Integer.class, enrollmentId);
	}

	private long otherCourseInSameRound(long enrollmentId, long courseId) {
		return jdbc.queryForObject("""
				SELECT id FROM courses WHERE round_id = (SELECT round_id FROM enrollments WHERE id = ?) AND id <> ?
				ORDER BY sort_order LIMIT 1""", Long.class, enrollmentId, courseId);
	}

	private String signup() throws Exception {
		String phone = "0108" + String.format("%07d", ThreadLocalRandom.current().nextInt(10_000_000));
		phones.add(phone);
		HttpResponse<String> res = post("/api/auth/signup", null, """
				{"loginId":"t%1$s","name":"홍길동","phone":"%s","password":"%s","privacyAgreed":true,"consentFormVersion":3,"loanMemberNo":"12345678901234","adultConfirmed":true}"""
				.formatted(phone, PASSWORD));
		assertThat(res.statusCode()).isEqualTo(201);
		return match(TOKEN, res.body());
	}

	private long currentCourseId() throws Exception {
		HttpResponse<String> res = get("/api/rounds/current", null);
		assertThat(res.body()).as("로컬에서는 시연용 회차로 신청 가능해야 함").contains("\"applyOpen\":true");
		return Long.parseLong(match(FIRST_COURSE_ID, res.body()));
	}

	private long enroll(String token, long courseId) throws Exception {
		HttpResponse<String> res = post("/api/enrollments", token, "{\"courseId\":" + courseId + "}");
		assertThat(res.statusCode()).isEqualTo(201);
		return Long.parseLong(match(ENROLLMENT_ID, res.body()));
	}

	private HttpResponse<String> change(String token, long enrollmentId, long courseId) throws Exception {
		return put("/api/enrollments/" + enrollmentId + "/course", token, "{\"courseId\":" + courseId + "}");
	}

	private static String match(Pattern p, String body) {
		Matcher m = p.matcher(body);
		assertThat(m.find()).as("응답에 값이 있어야 함: " + p.pattern()).isTrue();
		return m.group(1);
	}

	private HttpResponse<String> get(String path, String token) throws Exception {
		return send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).GET(), token);
	}

	private HttpResponse<String> post(String path, String token, String json) throws Exception {
		return send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
				.header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(json)), token);
	}

	private HttpResponse<String> put(String path, String token, String json) throws Exception {
		return send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
				.header("Content-Type", "application/json").PUT(HttpRequest.BodyPublishers.ofString(json)), token);
	}

	private HttpResponse<String> send(HttpRequest.Builder b, String token) throws Exception {
		if (token != null) {
			b.header("Authorization", "Bearer " + token);
		}
		return http.send(b.build(), HttpResponse.BodyHandlers.ofString());
	}
}
