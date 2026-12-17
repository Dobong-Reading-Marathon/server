package com.dobong.dobong.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.dobong.dobong.auth.AuthProperties;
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
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

class AdminPasswordChangeServiceTest {

	private static final Instant NOW = Instant.parse("2027-01-05T01:00:00Z");
	private static final String TEMP = "k7mq4tx9!a";
	private static final String NEW = "library2027!";
	private static final AdminPrincipal PRINCIPAL = new AdminPrincipal(2L, 7L, false, true);

	private final AdminRepository adminRepository = mock(AdminRepository.class);
	private final AdminSessionService sessionService = mock(AdminSessionService.class);
	private final PasswordEncoder encoder = new BCryptPasswordEncoder(4);
	private final AuthProperties authProperties = new AuthProperties(Duration.ofDays(30), Duration.ofDays(90),
			Duration.ofHours(12), 5, Duration.ofMinutes(15), 3, Duration.ofMinutes(10));
	private final AdminPasswordChangeService service = new AdminPasswordChangeService(adminRepository, sessionService,
			encoder, authProperties, Clock.fixed(NOW, ZoneId.of("Asia/Seoul")));

	private Admin admin;

	@BeforeEach
	void setUp() {
		admin = new Admin();
		ReflectionTestUtils.setField(admin, "id", 2L);
		ReflectionTestUtils.setField(admin, "name", "관리자");
		admin.resetPassword(encoder.encode(TEMP), NOW.plus(Duration.ofDays(3)));
		when(adminRepository.findById(2L)).thenReturn(Optional.of(admin));
	}

	@Test
	@DisplayName("변경하면 임시 상태가 풀리고, 지금 기기만 남기고 로그아웃")
	void change() {
		service.change(PRINCIPAL, TEMP, NEW);

		assertThat(admin.isMustChangePassword()).isFalse();
		assertThat(admin.getTempPasswordExpiresAt()).isNull();
		assertThat(encoder.matches(NEW, admin.getPasswordHash())).isTrue();
		verify(adminRepository).saveAndFlush(admin);
		verify(sessionService).revokeOthers(2L, 7L);
	}

	@Test
	@DisplayName("현재 비밀번호가 틀리면 400, 로그인 실패 1회로 기록")
	void wrongCurrent() {
		ApiException e = catchApi(() -> service.change(PRINCIPAL, "wrong-pass1!", NEW));

		assertThat(e.getCode()).isEqualTo("WRONG_CURRENT_PASSWORD");
		verify(adminRepository).recordLoginFailure(2L, NOW, 5, NOW.plus(Duration.ofMinutes(15)));
		verify(sessionService, never()).revokeOthers(anyLong(), anyLong());
	}

	@Test
	@DisplayName("잠긴 계정은 429")
	void locked() {
		ReflectionTestUtils.setField(admin, "lockedUntil", NOW.plusSeconds(60));

		assertThat(catchApi(() -> service.change(PRINCIPAL, TEMP, NEW)).getCode()).isEqualTo("ACCOUNT_LOCKED");
	}

	@Test
	@DisplayName("지금과 같은 비밀번호, 규칙 위반은 400")
	void samePasswordAndPolicy() {
		assertThat(catchApi(() -> service.change(PRINCIPAL, TEMP, TEMP)).getCode()).isEqualTo("SAME_PASSWORD");
		assertThat(catchApi(() -> service.change(PRINCIPAL, TEMP, "abcdefgh")).getCode()).isEqualTo("INVALID_PASSWORD");
		verify(adminRepository, never()).saveAndFlush(any());
	}

	@Test
	@DisplayName("임시 비밀번호가 만료됐으면 401")
	void tempExpired() {
		ReflectionTestUtils.setField(admin, "tempPasswordExpiresAt", NOW.minusSeconds(1));

		assertThat(catchApi(() -> service.change(PRINCIPAL, TEMP, NEW)).getCode()).isEqualTo("TEMP_PASSWORD_EXPIRED");
	}

	@Test
	@DisplayName("사용 중지된 계정은 401")
	void disabled() {
		admin.disable(1L, NOW);

		assertThat(catchApi(() -> service.change(PRINCIPAL, TEMP, NEW)).getCode()).isEqualTo("UNAUTHORIZED");
	}

	private static ApiException catchApi(Runnable call) {
		Throwable t = catchThrowable(call::run);
		assertThat(t).isInstanceOf(ApiException.class);
		return (ApiException) t;
	}
}
