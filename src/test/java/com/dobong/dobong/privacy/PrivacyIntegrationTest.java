package com.dobong.dobong.privacy;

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

/**
 * 실제 서버를 띄우고 HTTP로 처리방침 전문·동의문 조회와 동의 버전·대출자번호·성인 확인 저장을 확인. 로컬 DB 필요 (docker compose up -d).
 * 테스트가 만든 회원은 끝나고 지움.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class PrivacyIntegrationTest {

	private static final Pattern TOKEN = Pattern.compile("\"token\"\\s*:\\s*\"([^\"]+)\"");
	private static final Pattern VERSION = Pattern.compile("\"version\"\\s*:\\s*(\\d+)");
	// 가입에 꼭 필요한 대출자번호·성인 확인 (V23)
	private static final String REQUIRED = ",\"loanMemberNo\":\"12345678901234\",\"adultConfirmed\":true";

	@Value("${local.server.port}")
	private int port;

	@Autowired
	private JdbcTemplate jdbc;

	private final HttpClient http = HttpClient.newHttpClient();
	private String phone;

	@BeforeEach
	void setUp() {
		phone = "0109" + String.format("%07d", ThreadLocalRandom.current().nextInt(10_000_000));
	}

	@AfterEach
	void cleanUp() {
		jdbc.update("DELETE FROM users WHERE phone = ?", phone);
	}

	@Test
	@DisplayName("로그인 없이 처리방침 전문 200: 블록 배열, 제1조~제9조, 고친 조항(제7조)")
	void policyIsPublic() throws Exception {
		HttpResponse<String> res = get("/api/privacy-policy", null);

		assertThat(res.statusCode()).isEqualTo(200);
		assertThat(res.body()).contains("\"blocks\":[").contains("\"inEffect\"")
				.contains("제1조 개인정보의 처리 목적").contains("제9조 개인정보 처리방침의 변경")
				.contains("아래 제7조의 개인정보 열람청구").doesNotContain("제11조")
				.contains("비밀번호, 대출자번호, 만 19세 이상 확인 여부 및 일시").doesNotContain("(선택항목) 대출자번호")
				.contains("참가 회차 및 코스(가족 풀코스는 가족 대표자)");

		HttpResponse<String> versions = get("/api/privacy-policy/versions", null);
		assertThat(versions.statusCode()).isEqualTo(200);
		assertThat(versions.body()).contains("\"current\":true");
		assertThat(get("/api/privacy-policy/versions/" + version(res.body()), null).statusCode()).isEqualTo(200);
		assertThat(get("/api/privacy-policy/versions/9999", null).statusCode()).isEqualTo(404);
	}

	@Test
	@DisplayName("로그인 없이 동의문 200: 3번, 절 4개, 대출자번호·성인 확인이 필수항목, 가족 대표자, 자리표시 문안 없음 (V23, V24)")
	void consentFormIsPublic() throws Exception {
		HttpResponse<String> res = get("/api/consent-form", null);

		assertThat(res.statusCode()).isEqualTo(200);
		assertThat(res.body()).contains("\"version\":3")
				.contains("1. 수집·이용 목적").contains("2. 수집 항목").contains("3. 보유 및 이용 기간")
				.contains("4. 동의를 거부할 권리와 불이익").contains("회원 탈퇴 시까지")
				.contains("(필수항목) 성명, 휴대폰번호, 아이디, 비밀번호, 대출자번호, 만 19세 이상 확인 여부 및 일시")
				.contains("(선택항목) 독서 독려 알림 수신 동의 여부 및 일시")
				.contains("참가 회차 및 코스(가족 풀코스는 가족 대표자)")
				.doesNotContain(PlaceholderPolicyGuard.PLACEHOLDER);
	}

	@Test
	@DisplayName("받은 동의문 버전으로 가입하면 버전·대출자번호·성인 확인 시각이 저장되고, 내 동의 내역에 나온다")
	void signupStoresVersion() throws Exception {
		int version = currentVersion();

		HttpResponse<String> signup = signup(version, REQUIRED);
		assertThat(signup.statusCode()).isEqualTo(201);
		Integer saved = jdbc.queryForObject("""
				SELECT count(*) FROM users WHERE phone = ? AND privacy_agreed_version = ? AND loan_member_no = '12345678901234'
				  AND adult_confirmed_at IS NOT NULL AND optional_agreed_at IS NULL""", Integer.class, phone, version);
		assertThat(saved).isEqualTo(1);

		HttpResponse<String> consent = get("/api/users/me/privacy-consent", token(signup.body()));
		assertThat(consent.statusCode()).isEqualTo(200);
		assertThat(consent.body()).contains("\"consentFormVersion\":" + version)
				.contains("\"privacyAgreedAt\"").contains("\"optionalAgreed\":false").doesNotContain("\"adultConfirmedAt\":null")
				.contains("\"adultConfirmedAt\"").doesNotContain(phone).doesNotContain("12345678901234");
	}

	@Test
	@DisplayName("대출자번호가 없거나 비어 있으면 400, 회원이 만들어지지 않는다 (V23)")
	void loanMemberNoRequired() throws Exception {
		int version = currentVersion();

		for (String fields : new String[] {",\"adultConfirmed\":true", ",\"adultConfirmed\":true,\"loanMemberNo\":\"  \""}) {
			HttpResponse<String> res = signup(version, fields);
			assertThat(res.statusCode()).isEqualTo(400);
			assertThat(res.body()).contains("INVALID_INPUT").contains("loanMemberNo");
		}
		assertThat(jdbc.queryForObject("SELECT count(*) FROM users WHERE phone = ?", Integer.class, phone)).isZero();
	}

	@Test
	@DisplayName("대출회원번호는 숫자만 20자리 이하: 영문·하이픈·공백·21자리는 400, 20자리는 가입된다")
	void loanMemberNoFormat() throws Exception {
		int version = currentVersion();

		for (String value : new String[] {"D12345", "1234-5678", "1234 5678", " 12345678901234", "123456789012345678901"}) {
			HttpResponse<String> res = signup(version, ",\"adultConfirmed\":true,\"loanMemberNo\":\"" + value + "\"");
			assertThat(res.statusCode()).isEqualTo(400);
			assertThat(res.body()).contains("INVALID_INPUT").contains("loanMemberNo");
		}
		assertThat(jdbc.queryForObject("SELECT count(*) FROM users WHERE phone = ?", Integer.class, phone)).isZero();

		HttpResponse<String> ok = signup(version, ",\"adultConfirmed\":true,\"loanMemberNo\":\"12345678901234567890\"");
		assertThat(ok.statusCode()).isEqualTo(201);
		assertThat(jdbc.queryForObject("SELECT loan_member_no FROM users WHERE phone = ?", String.class, phone))
				.isEqualTo("12345678901234567890");
	}

	@Test
	@DisplayName("만 19세 이상 확인이 없거나 false면 400, 회원이 만들어지지 않는다 (V23)")
	void adultConfirmationRequired() throws Exception {
		int version = currentVersion();

		for (String fields : new String[] {",\"loanMemberNo\":\"12345678901234\"", ",\"loanMemberNo\":\"12345678901234\",\"adultConfirmed\":false"}) {
			HttpResponse<String> res = signup(version, fields);
			assertThat(res.statusCode()).isEqualTo(400);
			assertThat(res.body()).contains("INVALID_INPUT").contains("adultConfirmed");
		}
		assertThat(jdbc.queryForObject("SELECT count(*) FROM users WHERE phone = ?", Integer.class, phone)).isZero();
	}

	@Test
	@DisplayName("예전 선택항목 동의 optionalAgreed를 보내도 가입되고 저장하지 않는다 (프론트가 뺄 때까지)")
	void optionalAgreedIgnored() throws Exception {
		HttpResponse<String> res = signup(currentVersion(), REQUIRED + ",\"optionalAgreed\":true");

		assertThat(res.statusCode()).isEqualTo(201);
		assertThat(jdbc.queryForObject("SELECT count(*) FROM users WHERE phone = ? AND optional_agreed_at IS NULL",
				Integer.class, phone)).isEqualTo(1);
	}

	@Test
	@DisplayName("예전 필드 이름 privacyPolicyVersion으로 보내도 가입된다 (프론트가 바꿀 때까지)")
	void oldFieldName() throws Exception {
		HttpResponse<String> res = post("/api/auth/signup", """
				{"loginId":"t%1$s","name":"홍길동","phone":"%s","password":"reading2027!","privacyAgreed":true,"privacyPolicyVersion":%d%s}"""
				.formatted(phone, currentVersion(), REQUIRED));

		assertThat(res.statusCode()).isEqualTo(201);
	}

	@Test
	@DisplayName("현재와 다른 버전으로 가입하면 409이고 회원이 만들어지지 않는다. 버전이 없으면 400")
	void outdatedOrMissingVersion() throws Exception {
		HttpResponse<String> outdated = signup(currentVersion() + 1, REQUIRED);
		assertThat(outdated.statusCode()).isEqualTo(409);
		assertThat(outdated.body()).contains("PRIVACY_POLICY_OUTDATED");

		HttpResponse<String> missing = post("/api/auth/signup", """
				{"loginId":"t%1$s","name":"홍길동","phone":"%s","password":"reading2027!","privacyAgreed":true%s}""".formatted(phone, REQUIRED));
		assertThat(missing.statusCode()).isEqualTo(400);
		assertThat(missing.body()).contains("consentFormVersion");

		Integer count = jdbc.queryForObject("SELECT count(*) FROM users WHERE phone = ?", Integer.class, phone);
		assertThat(count).isZero();
	}

	@Test
	@DisplayName("내 동의 내역은 로그인 없이 401")
	void consentRequiresLogin() throws Exception {
		assertThat(get("/api/users/me/privacy-consent", null).statusCode()).isEqualTo(401);
	}

	// ------------------------------------------------------------ helpers

	// 현재 동의문 버전
	private int currentVersion() throws Exception {
		return Integer.parseInt(version(get("/api/consent-form", null).body()));
	}

	private static String version(String body) {
		Matcher m = VERSION.matcher(body);
		assertThat(m.find()).isTrue();
		return m.group(1);
	}

	// fields: 버전 뒤에 붙일 JSON 필드 (앞에 쉼표 포함)
	private HttpResponse<String> signup(int version, String fields) throws Exception {
		return post("/api/auth/signup", """
				{"loginId":"t%1$s","name":"홍길동","phone":"%s","password":"reading2027!","privacyAgreed":true,"consentFormVersion":%d%s}"""
				.formatted(phone, version, fields));
	}

	private static String token(String body) {
		Matcher m = TOKEN.matcher(body);
		assertThat(m.find()).as("응답에 token이 있어야 함").isTrue();
		return m.group(1);
	}

	private HttpResponse<String> get(String path, String token) throws Exception {
		HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).GET();
		if (token != null) {
			b.header("Authorization", "Bearer " + token);
		}
		return http.send(b.build(), HttpResponse.BodyHandlers.ofString());
	}

	private HttpResponse<String> post(String path, String json) throws Exception {
		HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
				.header("Content-Type", "application/json")
				.POST(HttpRequest.BodyPublishers.ofString(json))
				.build();
		return http.send(request, HttpResponse.BodyHandlers.ofString());
	}
}
