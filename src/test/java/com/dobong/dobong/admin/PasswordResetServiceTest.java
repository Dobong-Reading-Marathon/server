package com.dobong.dobong.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.dobong.dobong.admin.dto.PasswordResetResponse;
import com.dobong.dobong.auth.SessionService;
import com.dobong.dobong.common.ApiException;
import com.dobong.dobong.user.User;
import com.dobong.dobong.user.UserRepository;
import java.text.Normalizer;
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

class PasswordResetServiceTest {

	private static final Instant NOW = Instant.parse("2027-03-02T01:00:00Z");
	private static final String PHONE = "01012345678";
	private static final Long ADMIN_ID = 3L;

	private final UserRepository userRepository = mock(UserRepository.class);
	private final SessionService sessionService = mock(SessionService.class);
	private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4); // 테스트 속도용 낮은 강도
	private final PasswordResetService service = new PasswordResetService(userRepository, encoder, sessionService,
			new PasswordResetProperties(Duration.ofDays(3)), Clock.fixed(NOW, ZoneId.of("Asia/Seoul")));

	private User user;

	@BeforeEach
	void setUp() {
		user = User.create("hong123", "홍길동", PHONE, encoder.encode("reading2027!"), null, false, 1, NOW);
		ReflectionTestUtils.setField(user, "id", 12L);
		// 5번 틀려 잠긴 상태
		ReflectionTestUtils.setField(user, "failedLoginCount", 5);
		ReflectionTestUtils.setField(user, "lockedUntil", NOW.plusSeconds(600));
		when(userRepository.findByPhone(PHONE)).thenReturn(Optional.of(user));
	}

	@Test
	@DisplayName("무작위 임시 비밀번호로 초기화: 임시 상태·만료 3일·초기화 관리자 기록, 잠금 해제, 모든 로그인 해제")
	void resetRandom() {
		PasswordResetResponse res = service.reset(ADMIN_ID, " 홍길동 ", "010-1234-5678", null);

		assertThat(res.userId()).isEqualTo(12L);
		assertThat(res.loginId()).isEqualTo("hong123");
		assertThat(res.temporaryPassword()).hasSize(10);
		assertThat(res.expiresAt()).isEqualTo(NOW.plus(Duration.ofDays(3)));

		assertThat(encoder.matches(res.temporaryPassword(), user.getPasswordHash())).isTrue();
		assertThat(user.isMustChangePassword()).isTrue();
		assertThat(user.getTempPasswordExpiresAt()).isEqualTo(NOW.plus(Duration.ofDays(3)));
		assertThat(user.getPasswordResetBy()).isEqualTo(ADMIN_ID);
		assertThat(user.getPasswordResetAt()).isEqualTo(NOW);
		assertThat(user.getFailedLoginCount()).isZero();
		assertThat(user.isLocked(NOW)).isFalse();
		verify(sessionService).revokeAllForUser(12L);
	}

	@Test
	@DisplayName("관리자가 직접 정한 임시 비밀번호도 쓸 수 있다 (규칙에 맞으면)")
	void resetDirect() {
		PasswordResetResponse res = service.reset(ADMIN_ID, "홍길동", PHONE, "dobong2027!");

		assertThat(res.temporaryPassword()).isEqualTo("dobong2027!");
		assertThat(encoder.matches("dobong2027!", user.getPasswordHash())).isTrue();
	}

	@Test
	@DisplayName("직접 정한 임시 비밀번호가 규칙에 맞지 않으면 400이고 참가자를 조회하지 않는다")
	void resetDirectInvalid() {
		assertThatThrownBy(() -> service.reset(ADMIN_ID, "홍길동", PHONE, "1234abcd"))
				.isInstanceOf(ApiException.class).extracting("code").isEqualTo("INVALID_PASSWORD");
		verify(userRepository, never()).findByPhone(any());
	}

	@Test
	@DisplayName("이름이 다르거나 없는 번호면 같은 404, 아무것도 바뀌지 않는다")
	void notFound() {
		assertThatThrownBy(() -> service.reset(ADMIN_ID, "홍길순", PHONE, null))
				.isInstanceOf(ApiException.class).extracting("code").isEqualTo("USER_NOT_FOUND");
		assertThatThrownBy(() -> service.reset(ADMIN_ID, "홍길동", "01099998888", null))
				.isInstanceOf(ApiException.class).extracting("code").isEqualTo("USER_NOT_FOUND");
		assertThat(user.isMustChangePassword()).isFalse();
		verify(sessionService, never()).revokeAllForUser(any());
	}

	@Test
	@DisplayName("전화번호 형식이 틀리면 400 INVALID_PHONE")
	void badPhone() {
		assertThatThrownBy(() -> service.reset(ADMIN_ID, "홍길동", "12345", null))
				.isInstanceOf(ApiException.class).extracting("code").isEqualTo("INVALID_PHONE");
	}

	@Test
	@DisplayName("한글 조합 방식(NFD)이 달라도 같은 이름으로 본다")
	void nfdName() {
		String nfd = Normalizer.normalize("홍길동", Normalizer.Form.NFD);
		assertThat(service.reset(ADMIN_ID, nfd, PHONE, null).userId()).isEqualTo(12L);
	}
}
