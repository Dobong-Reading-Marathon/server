package com.dobong.dobong.privacy;

import com.dobong.dobong.privacy.dto.ConsentFormResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

/**
 * 서버 시작 시 처리방침 전문과 수집·이용 동의문을 검사 (F-0103, 이슈 4)
 *
 * - 처리방침 전문이 없거나, 현재 동의문이 없거나, 동의문에 자리표시 문안이 남아 있으면 문제
 * 운영(prod): 서버 시작 실패. 목적·보관 기간 고지 없이 개인정보를 받는 것을 막음
 * 그 밖(local, dev): 경고 로그만 남김
 * 도서관 문안을 받으면 새 Flyway 마이그레이션으로 교체.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PlaceholderPolicyGuard implements ApplicationRunner {

	static final String PLACEHOLDER = "[도서관 제공 문안]";

	private final PrivacyPolicyService privacyPolicyService;
	private final Environment environment;

	@Override
	public void run(ApplicationArguments args) {
		boolean prod = environment.acceptsProfiles(Profiles.of("prod"));

		if (privacyPolicyService.findCurrentPolicy().isEmpty()) {
			fail(prod, "개인정보 처리방침 전문이 없습니다.");
		}

		ConsentFormResponse form = privacyPolicyService.findCurrentConsentForm().orElse(null);
		if (form == null) {
			fail(prod, "시행 중인 개인정보 수집·이용 동의문이 없습니다.");
			return;
		}
		boolean hasPlaceholder = form.sections().stream()
				.anyMatch(s -> s.title().contains(PLACEHOLDER) || s.body().contains(PLACEHOLDER));
		if (hasPlaceholder) {
			fail(prod, "개인정보 수집·이용 동의문 " + form.version() + "번에 " + PLACEHOLDER
					+ "이 남아 있습니다. 도서관 문안으로 교체해야 합니다.");
		}
	}

	private static void fail(boolean prod, String message) {
		if (prod) {
			throw new IllegalStateException(message + " 운영 서버를 시작할 수 없습니다.");
		}
		log.warn("{} (운영에서는 서버 시작이 막힘)", message);
	}
}
