package com.dobong.dobong.privacy;

import com.dobong.dobong.common.ApiException;
import com.dobong.dobong.privacy.dto.ConsentFormResponse;
import com.dobong.dobong.privacy.dto.PrivacyConsentResponse;
import com.dobong.dobong.privacy.dto.PrivacyPolicyResponse;
import com.dobong.dobong.privacy.dto.PrivacyPolicyVersionResponse;
import com.dobong.dobong.user.User;
import com.dobong.dobong.user.UserRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 개인정보 처리방침 전문, 수집·이용 동의문, 내 동의 내역 (F-0103, 이슈 4)
 *
 * - 처리방침 전문: 시행 중인 최신 버전. 시행 중인 버전이 없으면(서비스 시작 전) 곧 시행될 첫 버전
 * - 동의문: 시행일이 오늘(한국 날짜) 이전인 버전 중 가장 큰 번호
 * - 이전 처리방침은 시행 중이었던 버전과 지금 보여 주는 버전만 공개 (앞으로 시행될 버전은 숨김)
 */
@Service
@RequiredArgsConstructor
public class PrivacyPolicyService {

	private final PrivacyPolicyRepository policyRepository;
	private final ConsentFormRepository consentFormRepository;
	private final ConsentFormSectionRepository sectionRepository;
	private final UserRepository userRepository;
	private final Clock clock;

	// ------------------------------------------------------------ 처리방침 전문

	@Transactional(readOnly = true)
	public Optional<PrivacyPolicyResponse> findCurrentPolicy() {
		return currentPolicy().map(this::toResponse);
	}

	@Transactional(readOnly = true)
	public PrivacyPolicyResponse policy() {
		return findCurrentPolicy().orElseThrow(PrivacyPolicyService::policyNotFound);
	}

	@Transactional(readOnly = true)
	public List<PrivacyPolicyVersionResponse> policyVersions() {
		Integer currentVersion = currentPolicy().map(PrivacyPolicy::getVersion).orElse(null);
		return policyRepository.findAllByOrderByVersionDesc().stream()
				.filter(p -> isPublic(p, currentVersion))
				.map(p -> new PrivacyPolicyVersionResponse(p.getVersion(), p.getEffectiveFrom(),
						p.getVersion().equals(currentVersion)))
				.toList();
	}

	@Transactional(readOnly = true)
	public PrivacyPolicyResponse policyVersion(int version) {
		Integer currentVersion = currentPolicy().map(PrivacyPolicy::getVersion).orElse(null);
		return policyRepository.findById(version)
				.filter(p -> isPublic(p, currentVersion))
				.map(this::toResponse)
				.orElseThrow(PrivacyPolicyService::policyNotFound);
	}

	// ------------------------------------------------------------ 수집·이용 동의문

	@Transactional(readOnly = true)
	public Optional<ConsentFormResponse> findCurrentConsentForm() {
		return currentConsentForm().map(form -> new ConsentFormResponse(
				form.getVersion(),
				form.getEffectiveFrom(),
				sectionRepository.findByVersionOrderBySortOrderAsc(form.getVersion()).stream()
						.map(s -> new ConsentFormResponse.Section(s.getTitle(), s.getBody()))
						.toList()));
	}

	@Transactional(readOnly = true)
	public ConsentFormResponse consentForm() {
		return findCurrentConsentForm().orElseThrow(PrivacyPolicyService::consentFormNotFound);
	}

	// 현재 동의문 버전. 회원가입에서 동의 버전으로 저장
	@Transactional(readOnly = true)
	public int currentConsentFormVersion() {
		return currentConsentForm().orElseThrow(PrivacyPolicyService::consentFormNotFound).getVersion();
	}

	@Transactional(readOnly = true)
	public PrivacyConsentResponse myConsent(Long userId) {
		User user = userRepository.findById(userId)
				.orElseThrow(() -> ApiException.unauthorized("UNAUTHORIZED", "로그인이 필요합니다."));
		return new PrivacyConsentResponse(
				user.getPrivacyAgreedVersion(),
				user.getPrivacyAgreedAt(),
				currentConsentFormVersion(),
				user.getOptionalAgreedAt() != null,
				user.getOptionalAgreedAt(),
				user.getReminderAgreedAt() != null,
				user.getReminderAgreedAt(),
				user.getAdultConfirmedAt());
	}

	// ------------------------------------------------------------

	private Optional<PrivacyPolicy> currentPolicy() {
		LocalDate today = LocalDate.now(clock);
		return policyRepository.findFirstByEffectiveFromLessThanEqualOrderByVersionDesc(today)
				.or(() -> policyRepository.findFirstByEffectiveFromAfterOrderByVersionAsc(today));
	}

	private Optional<ConsentForm> currentConsentForm() {
		return consentFormRepository.findFirstByEffectiveFromLessThanEqualOrderByVersionDesc(LocalDate.now(clock));
	}

	// 시행된 적 있거나 지금 보여 주는 버전만 공개
	private boolean isPublic(PrivacyPolicy policy, Integer currentVersion) {
		return !policy.getEffectiveFrom().isAfter(LocalDate.now(clock)) || policy.getVersion().equals(currentVersion);
	}

	private PrivacyPolicyResponse toResponse(PrivacyPolicy p) {
		boolean inEffect = !p.getEffectiveFrom().isAfter(LocalDate.now(clock));
		return new PrivacyPolicyResponse(p.getVersion(), p.getEffectiveFrom(), inEffect, p.getContent());
	}

	private static ApiException policyNotFound() {
		return ApiException.notFound("PRIVACY_POLICY_NOT_FOUND", "개인정보 처리방침을 찾을 수 없습니다.");
	}

	private static ApiException consentFormNotFound() {
		return ApiException.notFound("CONSENT_FORM_NOT_FOUND", "개인정보 수집·이용 동의문을 찾을 수 없습니다.");
	}
}
