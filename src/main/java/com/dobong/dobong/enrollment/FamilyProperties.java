package com.dobong.dobong.enrollment;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 가족 풀코스 설정 (application.yml 의 app.family, F-0203)
 *
 * @param maxSize           한 가족의 최대 인원 (대표 포함)
 * @param leaderCheckLimit  한 회원이 leaderCheckWindow 동안 대표 확인을 시도할 수 있는 횟수
 * @param leaderCheckWindow 대표 확인 시도를 세는 시간
 */
@ConfigurationProperties(prefix = "app.family")
public record FamilyProperties(int maxSize, int leaderCheckLimit, Duration leaderCheckWindow) {

	public FamilyProperties {
		if (maxSize < 2 || leaderCheckLimit <= 0 || leaderCheckWindow == null || leaderCheckWindow.isZero()
				|| leaderCheckWindow.isNegative()) {
			throw new IllegalStateException(
					"app.family.max-size는 2 이상, leader-check-limit·leader-check-window는 0보다 크게 설정하세요.");
		}
	}
}
