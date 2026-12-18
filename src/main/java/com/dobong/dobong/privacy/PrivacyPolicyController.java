package com.dobong.dobong.privacy;

import com.dobong.dobong.auth.AuthPrincipal;
import com.dobong.dobong.privacy.dto.ConsentFormResponse;
import com.dobong.dobong.privacy.dto.PrivacyConsentResponse;
import com.dobong.dobong.privacy.dto.PrivacyPolicyResponse;
import com.dobong.dobong.privacy.dto.PrivacyPolicyVersionResponse;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * 처리방침 전문·동의문은 로그인 없이 공개 (가입 전에 봐야 하고, 처리방침은 누구나 볼 수 있어야 함)
 */
@RestController
@RequiredArgsConstructor
public class PrivacyPolicyController {

	private final PrivacyPolicyService privacyPolicyService;

	// 개인정보 처리방침 전문 (현재)
	@GetMapping("/api/privacy-policy")
	public PrivacyPolicyResponse current() {
		return privacyPolicyService.policy();
	}

	// 처리방침 버전 목록 (이전 처리방침 보기)
	@GetMapping("/api/privacy-policy/versions")
	public List<PrivacyPolicyVersionResponse> versions() {
		return privacyPolicyService.policyVersions();
	}

	// 처리방침 특정 버전
	@GetMapping("/api/privacy-policy/versions/{version}")
	public PrivacyPolicyResponse version(@PathVariable int version) {
		return privacyPolicyService.policyVersion(version);
	}

	// 개인정보 수집·이용 동의문 (가입 화면)
	@GetMapping("/api/consent-form")
	public ConsentFormResponse consentForm() {
		return privacyPolicyService.consentForm();
	}

	// [F-0103] 내 개인정보 동의 내역. 로그인 필요
	@GetMapping("/api/users/me/privacy-consent")
	public PrivacyConsentResponse myConsent(@AuthenticationPrincipal AuthPrincipal principal) {
		return privacyPolicyService.myConsent(principal.userId());
	}
}
