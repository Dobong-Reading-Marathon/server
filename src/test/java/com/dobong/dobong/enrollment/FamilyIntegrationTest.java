package com.dobong.dobong.enrollment;

import static org.assertj.core.api.Assertions.assertThat;

import com.dobong.dobong.participant.ParticipantFamily;
import com.dobong.dobong.participant.ParticipantRepository;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * 실제 서버를 띄우고 HTTP로 가족 풀코스 대표·구성원 연결을 확인 (F-0203). 로컬 DB 필요 (docker compose up -d).
 * local 설정이라 시연용 회차(db/seed, 항상 신청 가능)가 현재 회차로 잡힘.
 * 테스트가 만든 회원·참가는 끝나고 지움 (구성원 참가부터).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class FamilyIntegrationTest {

	private static final String PASSWORD = "reading2027!";
	private static final Pattern TOKEN = Pattern.compile("\"token\"\\s*:\\s*\"([^\"]+)\"");
	private static final Pattern ROUND_ID = Pattern.compile("^\\{\\s*\"id\"\\s*:\\s*(\\d+)");

	@Value("${local.server.port}")
	private int port;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private ParticipantRepository participantRepository;

	private final HttpClient http = HttpClient.newHttpClient();
	private final List<String> phones = new ArrayList<>();
	private long familyCourseId;
	private long otherCourseId;

	@BeforeEach
	void setUp() throws Exception {
		HttpResponse<String> round = get("/api/rounds/current", null);
		assertThat(round.body()).as("로컬에서는 시연용 회차로 신청 가능해야 함").contains("\"applyOpen\":true");
		Matcher m = ROUND_ID.matcher(round.body());
		assertThat(m.find()).isTrue();
		long roundId = Long.parseLong(m.group(1));
		familyCourseId = jdbc.queryForObject(
				"SELECT id FROM courses WHERE round_id = ? AND is_family ORDER BY sort_order LIMIT 1", Long.class, roundId);
		otherCourseId = jdbc.queryForObject(
				"SELECT id FROM courses WHERE round_id = ? AND NOT is_family ORDER BY sort_order LIMIT 1", Long.class, roundId);
	}

	@AfterEach
	void cleanUp() {
		for (String phone : phones) {
			jdbc.update("""
					DELETE FROM enrollment_course_changes WHERE enrollment_id IN (
					  SELECT e.id FROM enrollments e JOIN users u ON u.id = e.user_id WHERE u.phone = ?)""", phone);
		}
		for (int i = phones.size() - 1; i >= 0; i--) {
			jdbc.update("DELETE FROM enrollments WHERE user_id IN (SELECT id FROM users WHERE phone = ?)", phones.get(i));
		}
		for (String phone : phones) {
			jdbc.update("DELETE FROM users WHERE phone = ?", phone);
		}
	}

	@Test
	@DisplayName("대표 신청 → 틀린 이름 400(같은 문구) → 구성원 연결 201 → 서로 이름만 보임 → 관리자 조회에 대표·구성원")
	void leaderAndMember() throws Exception {
		Signed leader = signup("김대표");
		Signed member = signup("이구성");

		HttpResponse<String> asLeader = enroll(leader.token(), "LEADER", null, null);
		assertThat(asLeader.statusCode()).isEqualTo(201);
		assertThat(asLeader.body()).contains("\"role\":\"LEADER\"").contains("\"leaderName\":\"김대표\"")
				.contains("\"size\":1");

		HttpResponse<String> wrongName = enroll(member.token(), "MEMBER", leader.loginId(), "박대표");
		HttpResponse<String> unknownId = enroll(member.token(), "MEMBER", "nobody9999", "김대표");
		assertThat(wrongName.statusCode()).isEqualTo(400);
		assertThat(wrongName.body()).contains("FAMILY_LEADER_NOT_FOUND");
		// 아이디가 없을 때와 이름이 틀릴 때 응답이 같아야 함 (가입 여부를 알 수 없게)
		assertThat(unknownId.body()).isEqualTo(wrongName.body());
		assertThat(count(member.phone())).isZero();

		HttpResponse<String> asMember = enroll(member.token(), "MEMBER", leader.loginId().toUpperCase(), " 김대표 ");
		assertThat(asMember.statusCode()).isEqualTo(201);
		assertThat(asMember.body()).contains("\"role\":\"MEMBER\"").contains("\"leaderName\":\"김대표\"")
				.contains("\"memberNames\":[\"이구성\"]").contains("\"size\":2").contains("\"leaderMissing\":false")
				.doesNotContain(leader.phone()).doesNotContain(leader.loginId());

		HttpResponse<String> leaderView = get("/api/enrollments/current", leader.token());
		assertThat(leaderView.body()).contains("\"memberNames\":[\"이구성\"]").doesNotContain(member.phone())
				.doesNotContain(member.loginId());

		long leaderEnrollmentId = enrollmentId(leader.phone());
		long memberEnrollmentId = enrollmentId(member.phone());
		ParticipantFamily leaderFamily = participantRepository.findById(leaderEnrollmentId).orElseThrow().family();
		ParticipantFamily memberFamily = participantRepository.findById(memberEnrollmentId).orElseThrow().family();
		assertThat(leaderFamily.role()).isEqualTo(FamilyRole.LEADER);
		assertThat(leaderFamily.memberCount()).isEqualTo(1);
		assertThat(memberFamily.leaderEnrollmentId()).isEqualTo(leaderEnrollmentId);
		assertThat(memberFamily.leaderName()).isEqualTo("김대표");
		assertThat(participantRepository.findFamilyMembers(leaderEnrollmentId))
				.extracting(ParticipantRepository.FamilyMemberRow::name).containsExactly("이구성");
	}

	@Test
	@DisplayName("구성원이 있는 대표는 코스 변경 409, 구성원이 다른 코스로 바꾸면 연결이 풀리고 대표도 바꿀 수 있음")
	void leaderCannotLeaveWithMembers() throws Exception {
		Signed leader = signup("김대표");
		Signed member = signup("이구성");
		assertThat(enroll(leader.token(), "LEADER", null, null).statusCode()).isEqualTo(201);
		assertThat(enroll(member.token(), "MEMBER", leader.loginId(), "김대표").statusCode()).isEqualTo(201);
		long leaderEnrollmentId = enrollmentId(leader.phone());
		long memberEnrollmentId = enrollmentId(member.phone());

		HttpResponse<String> blocked = changeCourse(leader.token(), leaderEnrollmentId, otherCourseId, null, null, null);
		assertThat(blocked.statusCode()).isEqualTo(409);
		assertThat(blocked.body()).contains("FAMILY_HAS_MEMBERS");

		HttpResponse<String> memberLeaves = changeCourse(member.token(), memberEnrollmentId, otherCourseId, null, null, null);
		assertThat(memberLeaves.statusCode()).isEqualTo(200);
		assertThat(memberLeaves.body()).contains("\"family\":null");
		assertThat(jdbc.queryForObject("SELECT family_role IS NULL AND family_leader_enrollment_id IS NULL FROM enrollments WHERE id = ?",
				Boolean.class, memberEnrollmentId)).isTrue();

		assertThat(changeCourse(leader.token(), leaderEnrollmentId, otherCourseId, null, null, null).statusCode()).isEqualTo(200);
	}

	@Test
	@DisplayName("대표 참가가 지워지면(탈퇴) 구성원은 '대표 없음', 다른 대표를 적어 다시 연결")
	void leaderWithdrawn() throws Exception {
		Signed leader = signup("김대표");
		Signed member = signup("이구성");
		Signed newLeader = signup("최대표");
		assertThat(enroll(leader.token(), "LEADER", null, null).statusCode()).isEqualTo(201);
		assertThat(enroll(member.token(), "MEMBER", leader.loginId(), "김대표").statusCode()).isEqualTo(201);
		assertThat(enroll(newLeader.token(), "LEADER", null, null).statusCode()).isEqualTo(201);

		// 탈퇴 때처럼 대표의 참가를 지움 (ON DELETE SET NULL)
		jdbc.update("DELETE FROM enrollments WHERE user_id IN (SELECT id FROM users WHERE phone = ?)", leader.phone());

		HttpResponse<String> orphan = get("/api/enrollments/current", member.token());
		assertThat(orphan.body()).contains("\"role\":\"MEMBER\"").contains("\"leaderMissing\":true")
				.contains("\"leaderName\":null");

		HttpResponse<String> relinked = changeCourse(member.token(), enrollmentId(member.phone()), familyCourseId,
				"MEMBER", newLeader.loginId(), "최대표");
		assertThat(relinked.statusCode()).isEqualTo(200);
		assertThat(relinked.body()).contains("\"leaderName\":\"최대표\"").contains("\"leaderMissing\":false");
	}

	@Test
	@DisplayName("가족 코스에 역할 없이 400 FAMILY_ROLE_REQUIRED, 구성원인데 대표 정보 없이 400, 이상한 역할 값 400")
	void invalidFamilyRequests() throws Exception {
		Signed me = signup("홍길동");

		HttpResponse<String> noRole = post("/api/enrollments", me.token(), "{\"courseId\":" + familyCourseId + "}");
		assertThat(noRole.statusCode()).isEqualTo(400);
		assertThat(noRole.body()).contains("FAMILY_ROLE_REQUIRED");

		HttpResponse<String> noLeader = enroll(me.token(), "MEMBER", null, null);
		assertThat(noLeader.statusCode()).isEqualTo(400);
		assertThat(noLeader.body()).contains("FAMILY_LEADER_REQUIRED");

		HttpResponse<String> badRole = post("/api/enrollments", me.token(),
				"{\"courseId\":" + familyCourseId + ",\"familyRole\":\"OWNER\"}");
		assertThat(badRole.statusCode()).isEqualTo(400);
		assertThat(count(me.phone())).isZero();
	}

	// ------------------------------------------------------------ helpers

	private record Signed(String token, String loginId, String phone) {
	}

	private Signed signup(String name) throws Exception {
		String phone = "0109" + String.format("%07d", ThreadLocalRandom.current().nextInt(10_000_000));
		phones.add(phone);
		String loginId = "t" + phone;
		HttpResponse<String> res = post("/api/auth/signup", null, """
				{"loginId":"%s","name":"%s","phone":"%s","password":"%s","privacyAgreed":true,"consentFormVersion":3,"loanMemberNo":"12345678901234","adultConfirmed":true}"""
				.formatted(loginId, name, phone, PASSWORD));
		assertThat(res.statusCode()).isEqualTo(201);
		Matcher m = TOKEN.matcher(res.body());
		assertThat(m.find()).isTrue();
		return new Signed(m.group(1), loginId, phone);
	}

	private HttpResponse<String> enroll(String token, String role, String leaderLoginId, String leaderName)
			throws Exception {
		return post("/api/enrollments", token, "{\"courseId\":" + familyCourseId + familyFields(role, leaderLoginId, leaderName) + "}");
	}

	private HttpResponse<String> changeCourse(String token, long enrollmentId, long courseId, String role,
			String leaderLoginId, String leaderName) throws Exception {
		return send("PUT", "/api/enrollments/" + enrollmentId + "/course", token,
				"{\"courseId\":" + courseId + familyFields(role, leaderLoginId, leaderName) + "}");
	}

	private static String familyFields(String role, String leaderLoginId, String leaderName) {
		return (role == null ? "" : ",\"familyRole\":\"" + role + "\"")
				+ (leaderLoginId == null ? "" : ",\"familyLeaderLoginId\":\"" + leaderLoginId + "\"")
				+ (leaderName == null ? "" : ",\"familyLeaderName\":\"" + leaderName + "\"");
	}

	private long enrollmentId(String phone) {
		return jdbc.queryForObject(
				"SELECT e.id FROM enrollments e JOIN users u ON u.id = e.user_id WHERE u.phone = ?", Long.class, phone);
	}

	private int count(String phone) {
		return jdbc.queryForObject(
				"SELECT count(*) FROM enrollments e JOIN users u ON u.id = e.user_id WHERE u.phone = ?", Integer.class, phone);
	}

	private HttpResponse<String> get(String path, String token) throws Exception {
		HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).GET();
		if (token != null) {
			b.header("Authorization", "Bearer " + token);
		}
		return http.send(b.build(), HttpResponse.BodyHandlers.ofString());
	}

	private HttpResponse<String> post(String path, String token, String json) throws Exception {
		return send("POST", path, token, json);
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
