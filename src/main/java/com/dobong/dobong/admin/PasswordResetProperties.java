package com.dobong.dobong.admin;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 비밀번호 초기화 설정 (application.yml 의 app.password-reset, F-0105)
 *
 * @param tempPasswordValidity 임시 비밀번호 유효 기간. 지나면 그 임시 비밀번호로 로그인할 수 없음
 */
@ConfigurationProperties(prefix = "app.password-reset")
public record PasswordResetProperties(Duration tempPasswordValidity) {

	public PasswordResetProperties {
		if (tempPasswordValidity == null || tempPasswordValidity.isZero() || tempPasswordValidity.isNegative()) {
			throw new IllegalStateException("app.password-reset.temp-password-validity 를 0보다 크게 설정하세요.");
		}
	}
}
