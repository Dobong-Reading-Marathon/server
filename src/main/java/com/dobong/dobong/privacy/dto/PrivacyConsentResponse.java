package com.dobong.dobong.privacy.dto;

import java.time.Instant;

/**
 * 내 개인정보 동의 내역
 *
 * @param consentFormVersion       내가 동의한 수집·이용 동의문 버전
 * @param privacyAgreedAt          필수항목 동의 일시 (회원가입 시각)
 * @param latestConsentFormVersion 현재 동의문 버전. consentFormVersion보다 크면 바뀐 동의문이 있음
 * @param optionalAgreed           동의문 1번의 선택항목(대출자번호) 동의 여부. 2번부터 가입자는 false
 * @param optionalAgreedAt         동의문 1번의 선택항목 동의 일시. 동의 안 했거나 2번부터 가입자는 null
 * @param reminderAgreed           독서 독려 알림 수신 동의 여부
 * @param reminderAgreedAt         알림 동의 일시. 동의 안 했으면 null
 * @param adultConfirmedAt         만 19세 이상 확인 일시 (V23). 그 전 가입자는 null
 */
public record PrivacyConsentResponse(
		int consentFormVersion,
		Instant privacyAgreedAt,
		int latestConsentFormVersion,
		boolean optionalAgreed,
		Instant optionalAgreedAt,
		boolean reminderAgreed,
		Instant reminderAgreedAt,
		Instant adultConfirmedAt) {
}
