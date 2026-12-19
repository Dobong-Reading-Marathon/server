package com.dobong.dobong.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.dobong.dobong.auth.AuthPrincipal;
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

class UserWithdrawalServiceTest {

	private static final Instant NOW = Instant.parse("2027-03-05T01:00:00Z");
	private static final String PASSWORD = "reading2027!";
	private static final AuthPrincipal PRINCIPAL = new AuthPrincipal(7L, 3L);
	private static final UserPurgeRepository.PurgeResult RESULT = new UserPurgeRepository.PurgeResult(1, 4);

	private final UserRepository userRepository = mock(UserRepository.class);
	private final UserPurgeRepository purgeRepository = mock(UserPurgeRepository.class);
	private final PasswordEncoder encoder = new BCryptPasswordEncoder(4);
	private final AuthProperties authProperties = new AuthProperties(Duration.ofDays(30), Duration.ofDays(90),
			Duration.ofHours(12), 5, Duration.ofMinutes(15), 3, Duration.ofMinutes(10));
	private final UserWithdrawalService service = new UserWithdrawalService(userRepository, purgeRepository, encoder,
			authProperties, Clock.fixed(NOW, ZoneId.of("Asia/Seoul")));

	private User user;

	@BeforeEach
	void setUp() {
		user = User.create("hong2027", "홍길동", "01012345678", encoder.encode(PASSWORD), null, false, 1, NOW);
		ReflectionTestUtils.setField(user, "id", 7L);
		when(userRepository.findById(7L)).thenReturn(Optional.of(user));
		when(userRepository.findByPhone("01012345678")).thenReturn(Optional.of(user));
		when(purgeRepository.purge(7L)).thenReturn(RESULT);
	}

	@Test
	@DisplayName("본인: 비밀번호가 맞으면 모든 데이터를 파기하고 본인 탈퇴로 기록")
	void withdrawSelf() {
		service.withdrawSelf(PRINCIPAL, PASSWORD);

		verify(purgeRepository).purge(7L);
		verify(purgeRepository).recordWithdrawal(7L, "SELF", null, RESULT);
	}

	@Test
	@DisplayName("본인: 비밀번호가 틀리면 400, 로그인 실패 1회 기록, 파기 안 함")
	void wrongPassword() {
		ApiException e = catchApi(() -> service.withdrawSelf(PRINCIPAL, "wrong-pass1!"));

		assertThat(e.getCode()).isEqualTo("WRONG_CURRENT_PASSWORD");
		verify(userRepository).recordLoginFailure(7L, NOW, 5, NOW.plus(Duration.ofMinutes(15)));
		verify(purgeRepository, never()).purge(anyLong());
	}

	@Test
	@DisplayName("본인: 잠긴 계정은 맞는 비밀번호여도 429, 파기 안 함")
	void locked() {
		ReflectionTestUtils.setField(user, "lockedUntil", NOW.plusSeconds(60));

		assertThat(catchApi(() -> service.withdrawSelf(PRINCIPAL, PASSWORD)).getCode()).isEqualTo("ACCOUNT_LOCKED");
		verify(purgeRepository, never()).purge(anyLong());
	}

	@Test
	@DisplayName("관리자: 이름과 전화번호가 맞으면 파기하고 처리한 관리자를 기록 (하이픈·공백 허용)")
	void withdrawByAdmin() {
		service.withdrawByAdmin(2L, " 홍길동 ", "010-1234-5678");

		verify(purgeRepository).purge(7L);
		verify(purgeRepository).recordWithdrawal(7L, "ADMIN", 2L, RESULT);
	}

	@Test
	@DisplayName("관리자: 이름이 다르거나 번호가 없으면 404, 번호 형식이 틀리면 400, 파기 안 함")
	void adminErrors() {
		assertThat(catchApi(() -> service.withdrawByAdmin(2L, "김철수", "010-1234-5678")).getCode())
				.isEqualTo("USER_NOT_FOUND");
		assertThat(catchApi(() -> service.withdrawByAdmin(2L, "홍길동", "010-9999-9999")).getCode())
				.isEqualTo("USER_NOT_FOUND");
		assertThat(catchApi(() -> service.withdrawByAdmin(2L, "홍길동", "12345")).getCode())
				.isEqualTo("INVALID_PHONE");
		verify(purgeRepository, never()).purge(anyLong());
		verify(purgeRepository, never()).recordWithdrawal(anyLong(), any(), any(), any());
	}

	private static ApiException catchApi(Runnable call) {
		Throwable t = catchThrowable(call::run);
		assertThat(t).isInstanceOf(ApiException.class);
		return (ApiException) t;
	}
}
