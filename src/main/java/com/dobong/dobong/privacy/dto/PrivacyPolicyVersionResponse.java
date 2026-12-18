package com.dobong.dobong.privacy.dto;

import java.time.LocalDate;

/**
 * 처리방침 버전 목록의 한 줄 (이전 처리방침 보기)
 *
 * @param current 지금 보여 주는 버전이면 true
 */
public record PrivacyPolicyVersionResponse(int version, LocalDate effectiveFrom, boolean current) {
}
