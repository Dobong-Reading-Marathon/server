package com.dobong.dobong.auth;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 아이디 찾기 설정 (application.yml 의 app.login-id-find)
 *
 * @param ipLimit     같은 IP에서 ipWindow 동안 허용하는 요청 수
 * @param ipWindow    IP 요청을 세는 시간
 * @param phoneLimit  같은 전화번호로 phoneWindow 동안 허용하는 요청 수 (IP를 바꿔 가며 한 사람을 노리는 것 방지)
 * @param phoneWindow 전화번호 요청을 세는 시간
 */
@ConfigurationProperties(prefix = "app.login-id-find")
public record LoginIdFindProperties(int ipLimit, Duration ipWindow, int phoneLimit, Duration phoneWindow) {

	public LoginIdFindProperties {
		if (ipLimit <= 0 || phoneLimit <= 0 || isNotPositive(ipWindow) || isNotPositive(phoneWindow)) {
			throw new IllegalStateException("app.login-id-find 의 limit, window 를 0보다 크게 설정하세요.");
		}
	}

	private static boolean isNotPositive(Duration d) {
		return d == null || d.isZero() || d.isNegative();
	}
}
