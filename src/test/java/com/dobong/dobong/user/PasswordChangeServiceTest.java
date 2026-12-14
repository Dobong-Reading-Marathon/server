package com.dobong.dobong.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.dobong.dobong.auth.AuthPrincipal;
import com.dobong.dobong.auth.AuthProperties;
import com.dobong.dobong.auth.SessionService;
import com.dobong.dobong.common.ApiException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

class PasswordChangeServiceTest {

	private static final Instant NOW = Instant.parse("2027-03-02T01:00:00Z");
	private static final String CURRENT = "reading2027!";
	private static final AuthPrincipal PRINCIPAL = new AuthPrincipal(12L, 99L);

	private final UserRepository userRepository = mock(UserRepository.class);
	private final SessionService sessionService = mock(SessionService.class);
	private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);
	private final AuthProperties authProperties = new AuthProperties(Duration.ofDays(30), Duration.ofDays(90),
			Duration.ofHours(12), 5, Duration.ofMinutes(15), 30, Duration.ofMinutes(10));
	private final PasswordChangeService service = new PasswordChangeService(userRepository, encoder, sessionService,
			authProperties, Clock.fixed(NOW, ZoneId.of("Asia/Seoul")));

	private User user;

	@BeforeEach
	void setUp() {
		user = User.create("hong123", "홍길동", "01012345678", encoder.encode(CURRENT), null, false, 1, NOW);
		ReflectionTestUtils.setField(user, "id", 12L);
		when(userRepository.findById(12L)).thenReturn(Optional.of(user));
	}

	@Test
	@DisplayName("현재 비밀번호가 맞으면 바꾸고, 지금 세션만 남긴다")
	void change() {
		service.change(PRINCIPAL, CURRENT, "newpass2028!");

		assertThat(encoder.matches("newpass2028!", user.getPasswordHash())).isTrue();
		assertThat(user.isMustChangePassword()).isFalse();
		verify(sessionService).keepOnlyAfterPasswordChange(12L, 99L);
	}

	@Test
	@DisplayName("임시 비밀번호 상태에서 바꾸면 임시 상태와 만료 시각이 지워진다")
	void changeFromTemporary() {
		user.resetPassword(encoder.encode("k7mq4tx9!a"), NOW.plus(Duration.ofDays(3)), 3L, NOW);

		service.change(new AuthPrincipal(12L, 99L, true), "k7mq4tx9!a", "newpass2028!");

		assertThat(user.isMustChangePassword()).isFalse();
		assertThat(user.getTempPasswordExpiresAt()).isNull();
		verify(sessionService).keepOnlyAfterPasswordChange(12L, 99L);
	}

	@Test
	@DisplayName("현재 비밀번호가 틀리면 400이고 로그인 실패로 센다")
	void wrongCurrent() {
		assertThatThrownBy(() -> service.change(PRINCIPAL, "wrong-pass1!", "newpass2028!"))
				.isInstanceOf(ApiException.class).extracting("code").isEqualTo("WRONG_CURRENT_PASSWORD");
		verify(userRepository).recordLoginFailure(eq(12L), eq(NOW), anyInt(), any());
		verify(sessionService, never()).keepOnlyAfterPasswordChange(any(), any());
	}

	@Test
	@DisplayName("잠긴 계정이면 429 ACCOUNT_LOCKED")
	void locked() {
		ReflectionTestUtils.setField(user, "lockedUntil", NOW.plusSeconds(600));

		assertThatThrownBy(() -> service.change(PRINCIPAL, CURRENT, "newpass2028!"))
				.isInstanceOf(ApiException.class).extracting("code").isEqualTo("ACCOUNT_LOCKED");
	}

	@Test
	@DisplayName("새 비밀번호가 지금과 같으면 400 SAME_PASSWORD")
	void same() {
		assertThatThrownBy(() -> service.change(PRINCIPAL, CURRENT, CURRENT))
				.isInstanceOf(ApiException.class).extracting("code").isEqualTo("SAME_PASSWORD");
	}

	@Test
	@DisplayName("새 비밀번호가 규칙에 맞지 않으면 400 INVALID_PASSWORD")
	void invalidNew() {
		assertThatThrownBy(() -> service.change(PRINCIPAL, CURRENT, "newpass2028"))
				.isInstanceOf(ApiException.class).extracting("code").isEqualTo("INVALID_PASSWORD");
	}

	@Test
	@DisplayName("임시 비밀번호가 만료됐으면 401 TEMP_PASSWORD_EXPIRED")
	void tempExpired() {
		user.resetPassword(encoder.encode("k7mq4tx9!a"), NOW.minusSeconds(1), 3L, NOW.minus(Duration.ofDays(3)));

		assertThatThrownBy(() -> service.change(PRINCIPAL, "k7mq4tx9!a", "newpass2028!"))
				.isInstanceOf(ApiException.class).extracting("code").isEqualTo("TEMP_PASSWORD_EXPIRED");
	}
}
