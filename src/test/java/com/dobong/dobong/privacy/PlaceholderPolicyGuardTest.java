package com.dobong.dobong.privacy;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.dobong.dobong.privacy.dto.ConsentFormResponse;
import com.dobong.dobong.privacy.dto.PrivacyPolicyResponse;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class PlaceholderPolicyGuardTest {

	private final PrivacyPolicyService service = mock(PrivacyPolicyService.class);

	private static ConsentFormResponse form(String body) {
		return new ConsentFormResponse(1, LocalDate.of(2026, 11, 1), List.of(
				new ConsentFormResponse.Section("1. 수집·이용 목적", "회원가입 및 관리"),
				new ConsentFormResponse.Section("4. 동의를 거부할 권리와 불이익", body)));
	}

	private static final PrivacyPolicyResponse POLICY =
			new PrivacyPolicyResponse(1, LocalDate.of(2027, 1, 1), false, "[]");

	@BeforeEach
	void setUp() {
		when(service.findCurrentPolicy()).thenReturn(Optional.of(POLICY));
	}

	private void run(String profile) {
		MockEnvironment env = new MockEnvironment();
		env.setActiveProfiles(profile);
		new PlaceholderPolicyGuard(service, env).run(null);
	}

	@Test
	@DisplayName("운영(prod)에서 동의문에 자리표시 문안이 남아 있으면 서버 시작 실패")
	void prodWithPlaceholderFails() {
		when(service.findCurrentConsentForm()).thenReturn(Optional.of(form(PlaceholderPolicyGuard.PLACEHOLDER)));

		assertThatThrownBy(() -> run("prod")).isInstanceOf(IllegalStateException.class);
	}

	@Test
	@DisplayName("운영(prod)에서 동의문이 없으면 서버 시작 실패")
	void prodWithoutConsentFormFails() {
		when(service.findCurrentConsentForm()).thenReturn(Optional.empty());

		assertThatThrownBy(() -> run("prod")).isInstanceOf(IllegalStateException.class);
	}

	@Test
	@DisplayName("운영(prod)에서 처리방침 전문이 없으면 서버 시작 실패")
	void prodWithoutPolicyFails() {
		when(service.findCurrentPolicy()).thenReturn(Optional.empty());
		when(service.findCurrentConsentForm()).thenReturn(Optional.of(form("거부할 권리가 있습니다.")));

		assertThatThrownBy(() -> run("prod")).isInstanceOf(IllegalStateException.class);
	}

	@Test
	@DisplayName("local에서는 문제가 있어도 경고만 하고 시작")
	void localOnlyWarns() {
		when(service.findCurrentPolicy()).thenReturn(Optional.empty());
		when(service.findCurrentConsentForm()).thenReturn(Optional.of(form(PlaceholderPolicyGuard.PLACEHOLDER)));

		assertThatCode(() -> run("local")).doesNotThrowAnyException();
	}

	@Test
	@DisplayName("전문과 실제 동의문이 있으면 운영에서도 시작")
	void prodWithRealTextStarts() {
		when(service.findCurrentConsentForm()).thenReturn(Optional.of(form("거부할 권리가 있습니다.")));

		assertThatCode(() -> run("prod")).doesNotThrowAnyException();
	}
}
