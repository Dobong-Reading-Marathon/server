package com.dobong.dobong.offline;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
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
 * 실제 서버를 띄우고 HTTP로 오프라인 접수자 등록을 확인 (F-0805). 로컬 DB 필요 (docker compose up -d).
 * 테스트용 회차(연도 2994)와 코스를 만들고, 끝나면 참가·회원·회차·관리자를 지움.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class OfflineRegistrationIntegrationTest {

	private static final String ADMIN_PASSWORD = "admin-pass-2027";
	private static final Pattern TOKEN = Pattern.compile("\"token\"\\s*:\\s*\"([^\"]+)\"");

	@Value("${local.server.port}")
	private int port;

	@Autowired
	private JdbcTemplate jdbc;

	private final HttpClient http = HttpClient.newHttpClient();
	private final List<String> phones = new ArrayList<>();
	private final List<Long> roundIds = new ArrayList<>();
	private String adminLoginId;
	private long adminId;
	private long roundId;
	private long courseId;
	private long familyCourseId;

	@BeforeEach
	void setUp() {
		adminLoginId = "test-admin-" + ThreadLocalRandom.current().nextInt(1_000_000);
		adminId = jdbc.queryForObject("INSERT INTO admins (login_id, password_hash, name) VALUES (?, ?, '테스트관리자') RETURNING id",
				Long.class, adminLoginId, new BCryptPasswordEncoder().encode(ADMIN_PASSWORD));
		// 신청 기간은 이미 지났지만 운영은 진행 중인 회차 (방문 접수는 등록 가능해야 함)
		roundId = newRound("2026-01-05", "2099-11-30");
		courseId = newCourse(roundId, "걷기코스", false, 1);
		familyCourseId = newCourse(roundId, "가족코스", true, 2);
	}

	@AfterEach
	void cleanUp() {
		for (Long id : roundIds) {
			jdbc.update("DELETE FROM enrollments WHERE round_id = ? AND family_leader_enrollment_id IS NOT NULL", id);
			jdbc.update("DELETE FROM enrollments WHERE round_id = ?", id);
			jdbc.update("DELETE FROM courses WHERE round_id = ?", id);
			jdbc.update("DELETE FROM rounds WHERE id = ?", id);
		}
		for (String phone : phones) {
			jdbc.update("DELETE FROM users WHERE phone = ?", phone);
		}
		jdbc.update("DELETE FROM admins WHERE login_id = ?", adminLoginId);
	}

	@Test
	@DisplayName("새 회원 등록 201: 아이디 자동(reader+숫자), 임시 비밀번호, 등록한 관리자·동의 버전·성인 확인 저장, 임시 비밀번호로 로그인")
	void registerNewMember() throws Exception {
		String phone = newPhone();

		HttpResponse<String> res = post("/api/admin/rounds/" + roundId + "/offline-registrations", adminLogin(),
				registerBody(phone, "", courseId, null, null));

		assertThat(res.statusCode()).isEqualTo(201);
		String loginId = field(res.body(), "loginId");
		String temporaryPassword = field(res.body(), "temporaryPassword");
		assertThat(loginId).matches("reader\\d{6}");
		assertThat(temporaryPassword).isNotBlank();
		assertThat(res.body()).contains("\"temporaryPasswordExpiresAt\"").contains("\"familyRole\":null")
				.doesNotContain(phone).doesNotContain("77880000000001");

		Map<String, Object> user = jdbc.queryForMap("""
				SELECT registered_by_admin_id, must_change_password, temp_password_expires_at IS NOT NULL AS has_expiry,
				       privacy_agreed_version, adult_confirmed_at IS NOT NULL AS adult, loan_member_no, reminder_agreed_at
				FROM users WHERE phone = ?""", phone);
		assertThat(((Number) user.get("registered_by_admin_id")).longValue()).isEqualTo(adminId);
		assertThat(user.get("must_change_password")).isEqualTo(true);
		assertThat(user.get("has_expiry")).isEqualTo(true);
		assertThat(user.get("privacy_agreed_version")).isEqualTo(
				jdbc.queryForObject("SELECT max(version) FROM consent_forms WHERE effective_from <= current_date", Integer.class));
		assertThat(user.get("adult")).isEqualTo(true);
		assertThat(user.get("loan_member_no")).isEqualTo("77880000000001");
		assertThat(user.get("reminder_agreed_at")).isNull();
		assertThat(jdbc.queryForObject("SELECT count(*) FROM enrollments e JOIN users u ON u.id = e.user_id WHERE u.phone = ? AND e.course_id = ?",
				Integer.class, phone, courseId)).isEqualTo(1);

		HttpResponse<String> login = post("/api/auth/login", null,
				"{\"loginId\":\"" + loginId + "\",\"password\":\"" + temporaryPassword + "\"}");
		assertThat(login.statusCode()).isEqualTo(200);
		assertThat(login.body()).contains("\"mustChangePassword\":true");
	}

	@Test
	@DisplayName("새 회원 등록: 직접 정한 아이디(대문자는 소문자로), 서면 동의·성인 확인 없거나 대출회원번호가 숫자가 아니면 400, 금지 아이디 400, 중복 번호 409")
	void registerValidation() throws Exception {
		String admin = adminLogin();
		String path = "/api/admin/rounds/" + roundId + "/offline-registrations";
		String phone = newPhone();

		HttpResponse<String> noConsent = post(path, admin, registerBody(phone, "", courseId, null, null)
				.replace("\"writtenConsentConfirmed\":true", "\"writtenConsentConfirmed\":false"));
		assertThat(noConsent.statusCode()).isEqualTo(400);
		assertThat(noConsent.body()).contains("writtenConsentConfirmed");
		HttpResponse<String> noAdult = post(path, admin, registerBody(phone, "", courseId, null, null)
				.replace(",\"adultConfirmed\":true", ""));
		assertThat(noAdult.statusCode()).isEqualTo(400);
		assertThat(noAdult.body()).contains("adultConfirmed");
		HttpResponse<String> badLoanNo = post(path, admin, registerBody(phone, "", courseId, null, null)
				.replace("77880000000001", "L-7788"));
		assertThat(badLoanNo.statusCode()).isEqualTo(400);
		assertThat(badLoanNo.body()).contains("loanMemberNo");
		HttpResponse<String> reserved = post(path, admin, registerBody(phone, "admin1", courseId, null, null));
		assertThat(reserved.statusCode()).isEqualTo(400);
		assertThat(reserved.body()).contains("INVALID_LOGIN_ID");
		assertThat(userCount(phone)).isZero();

		String loginId = "Visit" + phone.substring(5);
		HttpResponse<String> ok = post(path, admin, registerBody(phone, loginId, courseId, null, null));
		assertThat(ok.statusCode()).isEqualTo(201);
		assertThat(field(ok.body(), "loginId")).isEqualTo(loginId.toLowerCase());

		HttpResponse<String> duplicate = post(path, admin, registerBody(phone, "", courseId, null, null));
		assertThat(duplicate.statusCode()).isEqualTo(409);
		assertThat(duplicate.body()).contains("PHONE_ALREADY_REGISTERED");
	}

	@Test
	@DisplayName("다른 회차 코스 400, 없는 회차 404, 운영이 끝난 회차 409, 참가자 토큰 401")
	void roundAndCourseChecks() throws Exception {
		String admin = adminLogin();
		long endedRound = newRound("2020-01-06", "2020-11-30");
		long endedCourse = newCourse(endedRound, "지난코스", false, 1);

		HttpResponse<String> otherCourse = post("/api/admin/rounds/" + roundId + "/offline-registrations", admin,
				registerBody(newPhone(), "", endedCourse, null, null));
		assertThat(otherCourse.statusCode()).isEqualTo(400);
		assertThat(otherCourse.body()).contains("COURSE_NOT_IN_ROUND");

		HttpResponse<String> noRound = post("/api/admin/rounds/" + Long.MAX_VALUE + "/offline-registrations", admin,
				registerBody(newPhone(), "", courseId, null, null));
		assertThat(noRound.statusCode()).isEqualTo(404);

		HttpResponse<String> ended = post("/api/admin/rounds/" + endedRound + "/offline-registrations", admin,
				registerBody(newPhone(), "", endedCourse, null, null));
		assertThat(ended.statusCode()).isEqualTo(409);
		assertThat(ended.body()).contains("ROUND_ENDED");

		String participant = signup(newPhone(), "1");
		HttpResponse<String> asParticipant = post("/api/admin/rounds/" + roundId + "/offline-registrations", participant,
				registerBody(newPhone(), "", courseId, null, null));
		assertThat(asParticipant.statusCode()).isEqualTo(401);
	}

	@Test
	@DisplayName("기존 회원 참가 등록 201: 이름이 다르면 404, 두 번이면 409, 대출회원번호가 없는 회원은 입력해야 하고 채워짐")
	void enrollExistingMember() throws Exception {
		String admin = adminLogin();
		String path = "/api/admin/rounds/" + roundId + "/enrollments";
		String phone = newPhone();
		signup(phone, "12345678901234");

		HttpResponse<String> wrongName = post(path, admin, existingBody("김철수", phone, null, courseId));
		assertThat(wrongName.statusCode()).isEqualTo(404);
		assertThat(wrongName.body()).contains("USER_NOT_FOUND");

		HttpResponse<String> ok = post(path, admin, existingBody("홍길동", phone, "99990000000001", courseId));
		assertThat(ok.statusCode()).isEqualTo(201);
		assertThat(ok.body()).contains("\"temporaryPassword\":null").contains("\"loginId\":\"t" + phone + "\"");
		// 이미 있는 대출회원번호는 바꾸지 않음
		assertThat(jdbc.queryForObject("SELECT loan_member_no FROM users WHERE phone = ?", String.class, phone))
				.isEqualTo("12345678901234");

		HttpResponse<String> again = post(path, admin, existingBody("홍길동", phone, null, courseId));
		assertThat(again.statusCode()).isEqualTo(409);
		assertThat(again.body()).contains("ALREADY_ENROLLED");

		// V23 전 가입자처럼 대출회원번호·성인 확인이 없는 회원
		String oldPhone = newPhone();
		jdbc.update("""
				INSERT INTO users (login_id, name, phone, password_hash, privacy_agreed_at, privacy_agreed_version)
				VALUES (?, '이영희', ?, 'x', now(), 1)""", "old" + oldPhone.substring(3), oldPhone);
		HttpResponse<String> noLoan = post(path, admin, existingBody("이영희", oldPhone, null, courseId));
		assertThat(noLoan.statusCode()).isEqualTo(400);
		assertThat(noLoan.body()).contains("LOAN_MEMBER_NO_REQUIRED");
		HttpResponse<String> badLoanNo = post(path, admin, existingBody("이영희", oldPhone, "L-1", courseId));
		assertThat(badLoanNo.statusCode()).isEqualTo(400);
		assertThat(badLoanNo.body()).contains("INVALID_INPUT").contains("loanMemberNo");
		HttpResponse<String> filled = post(path, admin, existingBody("이영희", oldPhone, "1", courseId));
		assertThat(filled.statusCode()).isEqualTo(201);
		assertThat(jdbc.queryForObject(
				"SELECT loan_member_no = '1' AND adult_confirmed_at IS NOT NULL AND registered_by_admin_id IS NULL FROM users WHERE phone = ?",
				Boolean.class, oldPhone)).isTrue();
	}

	@Test
	@DisplayName("가족 풀코스: 대표 등록 → 대표 참가 id로 구성원 등록, 역할 없음 400, 대표가 아닌 참가 400(회원도 안 만들어짐)")
	void family() throws Exception {
		String admin = adminLogin();
		String path = "/api/admin/rounds/" + roundId + "/offline-registrations";

		HttpResponse<String> noRole = post(path, admin, registerBody(newPhone(), "", familyCourseId, null, null));
		assertThat(noRole.statusCode()).isEqualTo(400);
		assertThat(noRole.body()).contains("FAMILY_ROLE_REQUIRED");

		String leaderPhone = newPhone();
		HttpResponse<String> leader = post(path, admin, registerBody(leaderPhone, "", familyCourseId, "LEADER", null));
		assertThat(leader.statusCode()).isEqualTo(201);
		assertThat(leader.body()).contains("\"familyRole\":\"LEADER\"");
		long leaderEnrollmentId = Long.parseLong(field(leader.body(), "enrollmentId"));

		HttpResponse<String> member = post(path, admin,
				registerBody(newPhone(), "", familyCourseId, "MEMBER", leaderEnrollmentId));
		assertThat(member.statusCode()).isEqualTo(201);
		assertThat(member.body()).contains("\"familyRole\":\"MEMBER\"")
				.contains("\"familyLeaderEnrollmentId\":" + leaderEnrollmentId);

		long memberEnrollmentId = Long.parseLong(field(member.body(), "enrollmentId"));
		String notLeaderPhone = newPhone();
		HttpResponse<String> notLeader = post(path, admin,
				registerBody(notLeaderPhone, "", familyCourseId, "MEMBER", memberEnrollmentId));
		assertThat(notLeader.statusCode()).isEqualTo(400);
		assertThat(notLeader.body()).contains("FAMILY_LEADER_NOT_FOUND");
		// 참가가 실패하면 회원도 만들지 않음 (한 트랜잭션)
		assertThat(userCount(notLeaderPhone)).isZero();
	}

	// ------------------------------------------------------------ helpers

	private String registerBody(String phone, String loginId, long course, String role, Long leaderEnrollmentId) {
		return "{\"loginId\":\"" + loginId + "\",\"name\":\"박방문\",\"phone\":\"" + phone + "\",\"loanMemberNo\":\"77880000000001\""
				+ ",\"writtenConsentConfirmed\":true,\"adultConfirmed\":true,\"courseId\":" + course
				+ (role == null ? "" : ",\"familyRole\":\"" + role + "\"")
				+ (leaderEnrollmentId == null ? "" : ",\"familyLeaderEnrollmentId\":" + leaderEnrollmentId) + "}";
	}

	private static String existingBody(String name, String phone, String loanMemberNo, long course) {
		return "{\"name\":\"" + name + "\",\"phone\":\"" + phone + "\",\"adultConfirmed\":true,\"courseId\":" + course
				+ (loanMemberNo == null ? "" : ",\"loanMemberNo\":\"" + loanMemberNo + "\"") + "}";
	}

	private long newRound(String start, String end) {
		long id = jdbc.queryForObject("""
				INSERT INTO rounds (round_no, year, start_date, end_date, apply_start, apply_end)
				VALUES (?, 2994, CAST(? AS date), CAST(? AS date), CAST(? AS date), CAST(? AS date)) RETURNING id""",
				Long.class, ThreadLocalRandom.current().nextInt(1, 1_000_000), start, end, start, start);
		roundIds.add(id);
		return id;
	}

	private long newCourse(long round, String name, boolean family, int sortOrder) {
		return jdbc.queryForObject("""
				INSERT INTO courses (round_id, name, is_family, target_pages, target_reviews, target_books, sort_order)
				VALUES (?, ?, ?, 0, 5, 20, ?) RETURNING id""", Long.class, round, name, family, sortOrder);
	}

	private String newPhone() {
		String phone = "0109" + String.format("%07d", ThreadLocalRandom.current().nextInt(10_000_000));
		phones.add(phone);
		return phone;
	}

	private int userCount(String phone) {
		return jdbc.queryForObject("SELECT count(*) FROM users WHERE phone = ?", Integer.class, phone);
	}

	private String adminLogin() throws Exception {
		return token(post("/api/admin/auth/login", null, """
				{"loginId":"%s","password":"%s"}""".formatted(adminLoginId, ADMIN_PASSWORD)));
	}

	private String signup(String phone, String loanMemberNo) throws Exception {
		return token(post("/api/auth/signup", null, """
				{"loginId":"t%1$s","name":"홍길동","phone":"%1$s","password":"reading2027!","privacyAgreed":true,"consentFormVersion":3,"loanMemberNo":"%2$s","adultConfirmed":true}"""
				.formatted(phone, loanMemberNo)));
	}

	private static String token(HttpResponse<String> response) {
		Matcher m = TOKEN.matcher(response.body());
		assertThat(m.find()).as(response.body()).isTrue();
		return m.group(1);
	}

	// 응답 JSON의 문자열·숫자 값 하나 (null이면 null)
	private static String field(String json, String name) {
		Matcher m = Pattern.compile("\"" + name + "\"\\s*:\\s*(\"([^\"]*)\"|[0-9]+|null)").matcher(json);
		assertThat(m.find()).as(name + " in " + json).isTrue();
		return m.group(2) != null ? m.group(2) : ("null".equals(m.group(1)) ? null : m.group(1));
	}

	private HttpResponse<String> post(String path, String token, String json) throws Exception {
		HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
				.header("Content-Type", "application/json")
				.POST(HttpRequest.BodyPublishers.ofString(json));
		if (token != null) {
			b.header("Authorization", "Bearer " + token);
		}
		return http.send(b.build(), HttpResponse.BodyHandlers.ofString());
	}
}
