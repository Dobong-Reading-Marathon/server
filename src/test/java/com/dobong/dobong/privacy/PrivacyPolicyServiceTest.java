package com.dobong.dobong.privacy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.dobong.dobong.common.ApiException;
import com.dobong.dobong.privacy.dto.ConsentFormResponse;
import com.dobong.dobong.privacy.dto.PrivacyConsentResponse;
import com.dobong.dobong.privacy.dto.PrivacyPolicyResponse;
import com.dobong.dobong.privacy.dto.PrivacyPolicyVersionResponse;
import com.dobong.dobong.user.User;
import com.dobong.dobong.user.UserRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class PrivacyPolicyServiceTest {

	// 한국 시간 2026-11-01 00:30 (UTC로는 10월 31일). 날짜를 한국 기준으로 보는지 확인
	private static final Instant NOW = Instant.parse("2026-10-31T15:30:00Z");
	private static final LocalDate TODAY_KST = LocalDate.of(2026, 11, 1);
	private static final String BLOCKS = "[{\"type\":\"paragraph\",\"marker\":null,\"text\":\"본문\"}]";

	private final PrivacyPolicyRepository policyRepository = mock(PrivacyPolicyRepository.class);
	private final ConsentFormRepository consentFormRepository = mock(ConsentFormRepository.class);
	private final ConsentFormSectionRepository sectionRepository = mock(ConsentFormSectionRepository.class);
	private final UserRepository userRepository = mock(UserRepository.class);
	private final PrivacyPolicyService service = new PrivacyPolicyService(policyRepository, consentFormRepository,
			sectionRepository, userRepository, Clock.fixed(NOW, ZoneId.of("Asia/Seoul")));

	private static PrivacyPolicy policy(int version, LocalDate effectiveFrom) {
		PrivacyPolicy p = new PrivacyPolicy();
		ReflectionTestUtils.setField(p, "version", version);
		ReflectionTestUtils.setField(p, "effectiveFrom", effectiveFrom);
		ReflectionTestUtils.setField(p, "content", BLOCKS);
		return p;
	}

	private static ConsentForm form(int version, LocalDate effectiveFrom) {
		ConsentForm f = new ConsentForm();
		ReflectionTestUtils.setField(f, "version", version);
		ReflectionTestUtils.setField(f, "effectiveFrom", effectiveFrom);
		return f;
	}

	private static ConsentFormSection section(int order, String title, String body) {
		ConsentFormSection s = new ConsentFormSection();
		ReflectionTestUtils.setField(s, "version", 1);
		ReflectionTestUtils.setField(s, "sortOrder", order);
		ReflectionTestUtils.setField(s, "title", title);
		ReflectionTestUtils.setField(s, "body", body);
		return s;
	}

	@Test
	@DisplayName("처리방침 전문: 한국 날짜 기준 시행 중인 최신 버전, 블록은 저장된 그대로")
	void policyInEffect() {
		when(policyRepository.findFirstByEffectiveFromLessThanEqualOrderByVersionDesc(TODAY_KST))
				.thenReturn(Optional.of(policy(2, TODAY_KST)));

		PrivacyPolicyResponse res = service.policy();

		assertThat(res.version()).isEqualTo(2);
		assertThat(res.inEffect()).isTrue();
		assertThat(res.blocks()).isEqualTo(BLOCKS);
	}

	@Test
	@DisplayName("처리방침 전문: 시행 중인 버전이 없으면 곧 시행될 첫 버전 (서비스 시작 전)")
	void policyUpcoming() {
		when(policyRepository.findFirstByEffectiveFromLessThanEqualOrderByVersionDesc(TODAY_KST))
				.thenReturn(Optional.empty());
		when(policyRepository.findFirstByEffectiveFromAfterOrderByVersionAsc(TODAY_KST))
				.thenReturn(Optional.of(policy(1, LocalDate.of(2027, 1, 1))));

		PrivacyPolicyResponse res = service.policy();

		assertThat(res.version()).isEqualTo(1);
		assertThat(res.inEffect()).isFalse();
	}

	@Test
	@DisplayName("처리방침 전문: 하나도 없으면 404")
	void policyNotFound() {
		when(policyRepository.findFirstByEffectiveFromLessThanEqualOrderByVersionDesc(any())).thenReturn(Optional.empty());
		when(policyRepository.findFirstByEffectiveFromAfterOrderByVersionAsc(any())).thenReturn(Optional.empty());

		assertThatThrownBy(service::policy)
				.isInstanceOf(ApiException.class).hasFieldOrPropertyWithValue("code", "PRIVACY_POLICY_NOT_FOUND");
	}

	@Test
	@DisplayName("버전 목록·버전 조회: 시행된 버전과 지금 버전만 공개, 앞으로 시행될 버전은 404")
	void versions() {
		PrivacyPolicy v1 = policy(1, LocalDate.of(2026, 1, 1));
		PrivacyPolicy v2 = policy(2, TODAY_KST);
		PrivacyPolicy v3 = policy(3, LocalDate.of(2027, 6, 1));
		when(policyRepository.findFirstByEffectiveFromLessThanEqualOrderByVersionDesc(TODAY_KST)).thenReturn(Optional.of(v2));
		when(policyRepository.findAllByOrderByVersionDesc()).thenReturn(List.of(v3, v2, v1));
		when(policyRepository.findById(1)).thenReturn(Optional.of(v1));
		when(policyRepository.findById(3)).thenReturn(Optional.of(v3));

		assertThat(service.policyVersions()).extracting(PrivacyPolicyVersionResponse::version).containsExactly(2, 1);
		assertThat(service.policyVersions()).filteredOn(PrivacyPolicyVersionResponse::current)
				.extracting(PrivacyPolicyVersionResponse::version).containsExactly(2);
		assertThat(service.policyVersion(1).version()).isEqualTo(1);
		assertThatThrownBy(() -> service.policyVersion(3))
				.isInstanceOf(ApiException.class).hasFieldOrPropertyWithValue("code", "PRIVACY_POLICY_NOT_FOUND");
	}

	@Test
	@DisplayName("동의문: 한국 날짜 기준 현재 버전과 절을 순서대로")
	void consentForm() {
		when(consentFormRepository.findFirstByEffectiveFromLessThanEqualOrderByVersionDesc(TODAY_KST))
				.thenReturn(Optional.of(form(1, TODAY_KST)));
		when(sectionRepository.findByVersionOrderBySortOrderAsc(1)).thenReturn(List.of(
				section(1, "1. 수집·이용 목적", "회원가입 및 관리"),
				section(2, "2. 수집 항목", "(필수항목) 성명")));

		ConsentFormResponse res = service.consentForm();

		assertThat(res.version()).isEqualTo(1);
		assertThat(res.sections()).extracting(ConsentFormResponse.Section::title)
				.containsExactly("1. 수집·이용 목적", "2. 수집 항목");
		assertThat(service.currentConsentFormVersion()).isEqualTo(1);
	}

	@Test
	@DisplayName("동의문: 시행 중인 동의문이 없으면 404")
	void consentFormNotFound() {
		when(consentFormRepository.findFirstByEffectiveFromLessThanEqualOrderByVersionDesc(any()))
				.thenReturn(Optional.empty());

		assertThatThrownBy(service::consentForm)
				.isInstanceOf(ApiException.class).hasFieldOrPropertyWithValue("code", "CONSENT_FORM_NOT_FOUND");
		assertThatThrownBy(service::currentConsentFormVersion)
				.isInstanceOf(ApiException.class).hasFieldOrPropertyWithValue("code", "CONSENT_FORM_NOT_FOUND");
	}

	@Test
	@DisplayName("내 동의 내역: 동의문 버전과 일시, 현재 버전, 알림 동의, 성인 확인 일시. 새 가입자는 선택항목 동의 없음")
	void myConsent() {
		User user = User.create("hong123", "홍길동", "01012345678", "hash", "12345678901234", true, 1, NOW);
		when(userRepository.findById(7L)).thenReturn(Optional.of(user));
		when(consentFormRepository.findFirstByEffectiveFromLessThanEqualOrderByVersionDesc(TODAY_KST))
				.thenReturn(Optional.of(form(2, TODAY_KST)));

		PrivacyConsentResponse res = service.myConsent(7L);

		assertThat(res.consentFormVersion()).isEqualTo(1);
		assertThat(res.privacyAgreedAt()).isEqualTo(NOW);
		assertThat(res.latestConsentFormVersion()).isEqualTo(2);
		assertThat(res.optionalAgreed()).isFalse();
		assertThat(res.optionalAgreedAt()).isNull();
		assertThat(res.reminderAgreed()).isTrue();
		assertThat(res.adultConfirmedAt()).isEqualTo(NOW);
	}

	@Test
	@DisplayName("내 동의 내역: 동의문 1번 가입자는 선택항목 동의가 그대로 나오고 성인 확인 일시는 null")
	void myConsentOldMember() {
		User user = User.create("hong123", "홍길동", "01012345678", "hash", "12345678901234", false, 1, NOW);
		// V23 전 가입자 (선택항목 동의, 성인 확인 없음)
		ReflectionTestUtils.setField(user, "optionalAgreedAt", NOW);
		ReflectionTestUtils.setField(user, "adultConfirmedAt", null);
		when(userRepository.findById(7L)).thenReturn(Optional.of(user));
		when(consentFormRepository.findFirstByEffectiveFromLessThanEqualOrderByVersionDesc(TODAY_KST))
				.thenReturn(Optional.of(form(1, TODAY_KST)));

		PrivacyConsentResponse res = service.myConsent(7L);

		assertThat(res.optionalAgreed()).isTrue();
		assertThat(res.optionalAgreedAt()).isEqualTo(NOW);
		assertThat(res.reminderAgreed()).isFalse();
		assertThat(res.adultConfirmedAt()).isNull();
	}

	@Test
	@DisplayName("내 동의 내역: 회원이 없으면 401")
	void myConsentUserMissing() {
		when(userRepository.findById(8L)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.myConsent(8L))
				.isInstanceOf(ApiException.class).hasFieldOrPropertyWithValue("code", "UNAUTHORIZED");
	}
}
