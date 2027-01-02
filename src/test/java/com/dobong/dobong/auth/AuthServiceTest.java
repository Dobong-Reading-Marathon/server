package com.dobong.dobong.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.dobong.dobong.auth.dto.LoginResponse;
import com.dobong.dobong.auth.dto.SignupRequest;
import com.dobong.dobong.common.ApiException;
import com.dobong.dobong.privacy.PrivacyPolicyService;
import com.dobong.dobong.user.User;
import com.dobong.dobong.user.UserRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

class AuthServiceTest {

	private static final Instant NOW = Instant.parse("2027-01-05T01:00:00Z");
	private static final String PHONE = "01012345678";
	private static final String LOGIN_ID = "hong123";
	private static final String PASSWORD = "reading2027!";
	private static final String IP = "203.0.113.10";

	private final UserRepository userRepository = mock(UserRepository.class);
	// 테스트 속도를 위해 cost 4. 실제 서버는 기본값 10
	private final PasswordEncoder encoder = new BCryptPasswordEncoder(4);
	private final SessionService sessionService = mock(SessionService.class);
	// 로그인 IP 실패 한도는 테스트를 위해 3으로
	private final AuthProperties authProperties = new AuthProperties(Duration.ofDays(30), Duration.ofDays(90),
			Duration.ofHours(12), 5, Duration.ofMinutes(15), 3, Duration.ofMinutes(10));
	// 현재 처리방침 버전은 1로 가정
	private final PrivacyPolicyService privacyPolicyService = mock(PrivacyPolicyService.class);
	private final AuthService authService = new AuthService(userRepository, encoder, sessionService,
			privacyPolicyService, new SignupProperties(3, Duration.ofHours(1)), authProperties,
			Clock.fixed(NOW, ZoneId.of("Asia/Seoul")));

	@BeforeEach
	void stubSession() {
		when(privacyPolicyService.currentConsentFormVersion()).thenReturn(1);
		when(sessionService.issue(any(), anyBoolean()))
				.thenReturn(new SessionService.IssuedSession("token-value", NOW.plus(Duration.ofDays(30))));
	}

	private static SignupRequest request(String phone, String password) {
		return request(" Hong123 ", phone, password);
	}

	private static SignupRequest request(String loginId, String phone, String password) {
		return new SignupRequest(loginId, "  홍길동 ", phone, password, " 12345678901234 ", true, null, 1, null, true);
	}

	private User savedUser() {
		ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
		verify(userRepository).saveAndFlush(saved.capture());
		return saved.getValue();
	}

	@Test
	@DisplayName("가입하면 아이디는 소문자로, 번호는 숫자만, 비밀번호는 BCrypt 해시로, 동의 시각과 함께 저장한다")
	void savesUser() {
		authService.signup(request("010-1234-5678", PASSWORD), IP);

		User user = savedUser();
		assertThat(user.getLoginId()).isEqualTo(LOGIN_ID);
		assertThat(user.getName()).isEqualTo("홍길동");
		assertThat(user.getPhone()).isEqualTo(PHONE);
		assertThat(user.getLoanMemberNo()).isEqualTo("12345678901234");
		assertThat(user.getPasswordHash()).isNotEqualTo(PASSWORD).startsWith("$2");
		assertThat(encoder.matches(PASSWORD, user.getPasswordHash())).isTrue();
		assertThat(user.getPrivacyAgreedAt()).isEqualTo(NOW);
		assertThat(user.getPrivacyAgreedVersion()).isEqualTo(1);
		assertThat(user.getOptionalAgreedAt()).isNull();
		assertThat(user.getAdultConfirmedAt()).isEqualTo(NOW);
		assertThat(user.isMustChangePassword()).isFalse();
	}

	@Test
	@DisplayName("대출회원번호가 없거나 비어 있으면 400, 저장 안 함 (V23)")
	void loanMemberNoRequired() {
		for (String loanMemberNo : new String[] {null, "  "}) {
			ApiException e = (ApiException) org.assertj.core.api.Assertions.catchThrowable(() -> authService.signup(
					new SignupRequest(LOGIN_ID, "홍길동", PHONE, PASSWORD, loanMemberNo, true, null, 1, null, true), IP));
			assertThat(e.getCode()).isEqualTo("INVALID_INPUT");
		}
		verify(userRepository, never()).saveAndFlush(any());
	}

	@Test
	@DisplayName("독서 독려 알림에 동의하면 동의 시각을 저장한다")
	void reminderAgreed() {
		authService.signup(new SignupRequest(LOGIN_ID, "홍길동", PHONE, PASSWORD, "12345678901234", true, true, 1, null, true), IP);

		assertThat(savedUser().getReminderAgreedAt()).isEqualTo(NOW);
	}

	@Test
	@DisplayName("독서 독려 알림에 동의하지 않거나 값을 보내지 않으면 null")
	void reminderNotAgreed() {
		authService.signup(new SignupRequest(LOGIN_ID, "홍길동", PHONE, PASSWORD, "12345678901234", true, false, 1, null, true), IP);
		authService.signup(new SignupRequest("kim456", "홍길동", "01099998888", PASSWORD, "12345678901234", true, null, 1, null, true), IP);

		ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
		verify(userRepository, times(2)).saveAndFlush(saved.capture());
		assertThat(saved.getAllValues()).allSatisfy(u -> assertThat(u.getReminderAgreedAt()).isNull());
	}

	@Test
	@DisplayName("화면에 보여 준 처리방침 버전이 현재 버전과 다르면 409이고 저장하지 않는다 (F-0103)")
	void outdatedPrivacyPolicy() {
		SignupRequest old = new SignupRequest(LOGIN_ID, "홍길동", PHONE, PASSWORD, "12345678901234", true, null, 2, null, true);

		assertThatThrownBy(() -> authService.signup(old, IP))
				.isInstanceOf(ApiException.class).extracting("code").isEqualTo("PRIVACY_POLICY_OUTDATED");
		verify(userRepository, never()).saveAndFlush(any());
	}

	@Test
	@DisplayName("만 19세 이상 확인이 없거나 false면 400, 저장 안 함 (V23)")
	void adultConfirmationRequired() {
		for (Boolean adultConfirmed : new Boolean[] {null, false}) {
			ApiException e = (ApiException) org.assertj.core.api.Assertions.catchThrowable(() -> authService.signup(
					new SignupRequest(LOGIN_ID, "홍길동", PHONE, PASSWORD, "12345678901234", true, null, 1, null, adultConfirmed), IP));
			assertThat(e.getCode()).isEqualTo("INVALID_INPUT");
		}
		verify(userRepository, never()).saveAndFlush(any());
	}

	@Test
	@DisplayName("예전 선택항목 동의 optionalAgreed는 false여도 가입되고 저장하지 않는다 (V23)")
	void optionalAgreedIgnored() {
		authService.signup(new SignupRequest(LOGIN_ID, "홍길동", PHONE, PASSWORD, "12345678901234", true, null, 1, false, true), IP);

		assertThat(savedUser().getOptionalAgreedAt()).isNull();
	}

	@Test
	@DisplayName("이미 가입된 번호면 409")
	void duplicate() {
		when(userRepository.existsByPhone(PHONE)).thenReturn(true);

		assertThatThrownBy(() -> authService.signup(request(PHONE, PASSWORD), IP))
				.isInstanceOf(ApiException.class).extracting("code").isEqualTo("PHONE_ALREADY_REGISTERED");
		verify(userRepository, never()).saveAndFlush(any());
	}

	@Test
	@DisplayName("동시에 같은 번호로 가입해 DB가 막아도 409")
	void concurrentDuplicate() {
		when(userRepository.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("duplicate"));

		assertThatThrownBy(() -> authService.signup(request(PHONE, PASSWORD), IP))
				.isInstanceOf(ApiException.class).extracting("code").isEqualTo("PHONE_ALREADY_REGISTERED");
	}

	@Test
	@DisplayName("이미 있는 아이디면 409 LOGIN_ID_TAKEN. 번호도 겹치면 아이디 오류를 먼저 알려 준다")
	void duplicateLoginId() {
		when(userRepository.existsByLoginId(LOGIN_ID)).thenReturn(true);
		when(userRepository.existsByPhone(PHONE)).thenReturn(true);

		assertThatThrownBy(() -> authService.signup(request(PHONE, PASSWORD), IP))
				.isInstanceOf(ApiException.class).extracting("code").isEqualTo("LOGIN_ID_TAKEN");
		verify(userRepository, never()).saveAndFlush(any());
	}

	@Test
	@DisplayName("동시에 같은 아이디로 가입해 DB의 아이디 UNIQUE가 막으면 409 LOGIN_ID_TAKEN")
	void concurrentDuplicateLoginId() {
		when(userRepository.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException(
				"could not execute statement", new RuntimeException(
						"duplicate key value violates unique constraint \"" + AuthService.LOGIN_ID_UNIQUE_CONSTRAINT + "\"")));

		assertThatThrownBy(() -> authService.signup(request(PHONE, PASSWORD), IP))
				.isInstanceOf(ApiException.class).extracting("code").isEqualTo("LOGIN_ID_TAKEN");
	}

	@Test
	@DisplayName("아이디 규칙 위반이면 400 INVALID_LOGIN_ID")
	void invalidLoginId() {
		assertThatThrownBy(() -> authService.signup(request("admin", PHONE, PASSWORD), IP))
				.isInstanceOf(ApiException.class).extracting("code").isEqualTo("INVALID_LOGIN_ID");
		verify(userRepository, never()).saveAndFlush(any());
	}

	@Test
	@DisplayName("휴대폰 번호 형식이 아니면 400 INVALID_PHONE")
	void invalidPhone() {
		assertThatThrownBy(() -> authService.signup(request("02-123-4567", PASSWORD), IP))
				.isInstanceOf(ApiException.class).extracting("code").isEqualTo("INVALID_PHONE");
	}

	@Test
	@DisplayName("비밀번호 규칙 위반이면 400 INVALID_PASSWORD")
	void invalidPassword() {
		assertThatThrownBy(() -> authService.signup(request(PHONE, "12345678"), IP))
				.isInstanceOf(ApiException.class).extracting("code").isEqualTo("INVALID_PASSWORD");
		verify(userRepository, never()).saveAndFlush(any());
	}

	@Test
	@DisplayName("같은 IP에서 한도를 넘으면 429. 다른 IP는 영향 없음")
	void ipLimit() {
		for (int i = 0; i < 3; i++) { // 한도 3
			authService.signup(request("user" + i + "x", "0101111000" + i, PASSWORD), IP);
		}

		assertThatThrownBy(() -> authService.signup(request("user9x", "01011110009", PASSWORD), IP))
				.isInstanceOf(ApiException.class).extracting("code").isEqualTo("TOO_MANY_REQUESTS");
		authService.signup(request("user9x", "01011110009", PASSWORD), "198.51.100.1");
	}

	// ---------------------------------------------------------------- 가입 후 자동 로그인

	@Test
	@DisplayName("가입하면 로그인 상태 유지 기준으로 세션을 발급하고 토큰과 내 정보를 응답한다")
	void signupIssuesSession() {
		LoginResponse res = authService.signup(request(PHONE, PASSWORD), IP);

		verify(sessionService).issue(any(), eq(true));
		assertThat(res.token()).isEqualTo("token-value");
		assertThat(res.user().name()).isEqualTo("홍길동");
		assertThat(res.user().loginId()).isEqualTo(LOGIN_ID);
	}

	// ---------------------------------------------------------------- 로그인

	private User existingUser() {
		return User.create(LOGIN_ID, "홍길동", PHONE, encoder.encode(PASSWORD), null, true, 1, NOW);
	}

	@Test
	@DisplayName("비밀번호가 맞으면 rememberMe 값대로 세션을 발급한다")
	void loginSuccess() {
		when(userRepository.findByLoginId(LOGIN_ID)).thenReturn(Optional.of(existingUser()));

		LoginResponse res = authService.login(" HONG123 ", PASSWORD, false, IP); // 대소문자, 앞뒤 공백 무시

		verify(sessionService).issue(any(), eq(false));
		assertThat(res.token()).isEqualTo("token-value");
		assertThat(res.user().reminderAgreed()).isTrue();
		verify(userRepository, never()).resetLoginFailures(any());
	}

	@Test
	@DisplayName("임시 비밀번호로 로그인하면 비밀번호 변경 전용 세션을 발급하고 mustChangePassword true (F-0105)")
	void loginWithTemporaryPassword() {
		User user = existingUser();
		user.resetPassword(encoder.encode("k7mq4tx9!a"), NOW.plusSeconds(3600), 3L, NOW);
		when(userRepository.findByLoginId(LOGIN_ID)).thenReturn(Optional.of(user));
		when(sessionService.issueForPasswordChange(any(), anyBoolean()))
				.thenReturn(new SessionService.IssuedSession("temp-token", NOW.plusSeconds(60)));

		LoginResponse res = authService.login(LOGIN_ID, "k7mq4tx9!a", true, IP);

		verify(sessionService).issueForPasswordChange(any(), eq(true));
		verify(sessionService, never()).issue(any(), anyBoolean());
		assertThat(res.user().mustChangePassword()).isTrue();
	}

	@Test
	@DisplayName("임시 비밀번호가 만료됐으면 비밀번호가 맞아도 401 TEMP_PASSWORD_EXPIRED, 세션 없음")
	void loginWithExpiredTemporaryPassword() {
		User user = existingUser();
		user.resetPassword(encoder.encode("k7mq4tx9!a"), NOW.minusSeconds(1), 3L, NOW.minusSeconds(3600));
		when(userRepository.findByLoginId(LOGIN_ID)).thenReturn(Optional.of(user));

		assertThatThrownBy(() -> authService.login(LOGIN_ID, "k7mq4tx9!a", true, IP))
				.isInstanceOf(ApiException.class).extracting("code").isEqualTo("TEMP_PASSWORD_EXPIRED");
		verify(sessionService, never()).issue(any(), anyBoolean());
		verify(sessionService, never()).issueForPasswordChange(any(), anyBoolean());
	}

	@Test
	@DisplayName("만료된 임시 비밀번호라도 비밀번호가 틀리면 평소처럼 401 INVALID_CREDENTIALS")
	void loginWithExpiredTemporaryPasswordWrong() {
		User user = existingUser();
		user.resetPassword(encoder.encode("k7mq4tx9!a"), NOW.minusSeconds(1), 3L, NOW.minusSeconds(3600));
		when(userRepository.findByLoginId(LOGIN_ID)).thenReturn(Optional.of(user));

		assertThatThrownBy(() -> authService.login(LOGIN_ID, "wrong-pass1!", true, IP))
				.isInstanceOf(ApiException.class).extracting("code").isEqualTo("INVALID_CREDENTIALS");
	}

	@Test
	@DisplayName("비밀번호가 틀리면 실패를 DB에서 한 번에 기록하고, 없는 아이디와 같은 문구로 실패한다")
	void loginWrongPassword() {
		User user = existingUser();
		when(userRepository.findByLoginId(LOGIN_ID)).thenReturn(Optional.of(user));

		assertThatThrownBy(() -> authService.login(LOGIN_ID, "wrongpass1", true, IP))
				.isInstanceOf(ApiException.class)
				.hasMessage(AuthService.INVALID_CREDENTIALS)
				.extracting("code").isEqualTo("INVALID_CREDENTIALS");
		verify(userRepository).recordLoginFailure(user.getId(), NOW, 5, NOW.plus(Duration.ofMinutes(15)));
		verify(sessionService, never()).issue(any(), anyBoolean());
	}

	@Test
	@DisplayName("없는 아이디도 같은 문구로 실패한다 (가입 여부 노출 방지)")
	void loginUnknownLoginId() {
		when(userRepository.findByLoginId(LOGIN_ID)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> authService.login(LOGIN_ID, PASSWORD, true, IP))
				.isInstanceOf(ApiException.class)
				.hasMessage(AuthService.INVALID_CREDENTIALS);
		verify(userRepository, never()).recordLoginFailure(any(), any(), anyInt(), any());
	}

	@Test
	@DisplayName("잠긴 계정은 비밀번호가 맞아도 429 ACCOUNT_LOCKED")
	void loginLocked() {
		User locked = mock(User.class);
		when(locked.isLocked(NOW)).thenReturn(true);
		when(userRepository.findByLoginId(LOGIN_ID)).thenReturn(Optional.of(locked));

		assertThatThrownBy(() -> authService.login(LOGIN_ID, PASSWORD, true, IP))
				.isInstanceOf(ApiException.class).extracting("code").isEqualTo("ACCOUNT_LOCKED");
		verify(sessionService, never()).issue(any(), anyBoolean());
	}

	@Test
	@DisplayName("이전에 틀린 기록이 있으면 로그인 성공 시 초기화한다")
	void loginResetsFailures() {
		User user = mock(User.class);
		when(user.getId()).thenReturn(7L);
		when(user.getPasswordHash()).thenReturn(encoder.encode(PASSWORD));
		when(user.hasLoginFailures()).thenReturn(true);
		when(userRepository.findByLoginId(LOGIN_ID)).thenReturn(Optional.of(user));

		authService.login(LOGIN_ID, PASSWORD, true, IP);

		verify(userRepository).resetLoginFailures(7L);
	}

	@Test
	@DisplayName("같은 IP에서 실패가 한도를 넘으면 429. 다른 IP는 영향 없음")
	void loginIpLimit() {
		when(userRepository.findByLoginId(any())).thenReturn(Optional.empty());
		for (int i = 0; i < 3; i++) { // 한도 3
			assertThatThrownBy(() -> authService.login(LOGIN_ID, PASSWORD, true, IP)).isInstanceOf(ApiException.class);
		}

		assertThatThrownBy(() -> authService.login(LOGIN_ID, PASSWORD, true, IP))
				.isInstanceOf(ApiException.class).extracting("code").isEqualTo("TOO_MANY_REQUESTS");

		when(userRepository.findByLoginId(LOGIN_ID)).thenReturn(Optional.of(existingUser()));
		assertThat(authService.login(LOGIN_ID, PASSWORD, true, "198.51.100.1").token()).isEqualTo("token-value");
	}

	@Test
	@DisplayName("전화번호를 넣으면 아이디로만 찾아서 실패한다 (전화번호는 로그인에 쓰지 않음)")
	void loginNeverUsesPhone() {
		assertThatThrownBy(() -> authService.login(PHONE, PASSWORD, true, IP))
				.isInstanceOf(ApiException.class).extracting("code").isEqualTo("INVALID_CREDENTIALS");
		verify(userRepository).findByLoginId(PHONE);
	}

	// ---------------------------------------------------------------- 로그아웃

	@Test
	@DisplayName("로그아웃하면 그 세션만 삭제한다")
	void logout() {
		authService.logout(new AuthPrincipal(1L, 99L));

		verify(sessionService).revoke(99L);
	}
}
