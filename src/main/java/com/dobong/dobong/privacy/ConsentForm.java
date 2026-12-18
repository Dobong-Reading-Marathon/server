package com.dobong.dobong.privacy;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 개인정보 수집·이용 동의문 버전 (consent_forms 테이블, V8에서 만들고 V14에서 이름 변경)
 *
 * - 가입할 때 동의받는 글. 회원은 동의한 버전 번호를 가짐 (users.privacy_agreed_version)
 * - 처리방침 전문(PrivacyPolicy)과 다른 문서
 * - Flyway로만 추가. 이 엔티티로 INSERT·UPDATE하지 않음
 */
@Entity
@Table(name = "consent_forms")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ConsentForm {

	@Id
	private Integer version;

	// 이 날짜(한국 날짜)부터 현재 버전
	@Column(name = "effective_from", nullable = false)
	private LocalDate effectiveFrom;

	@Column(name = "created_at", nullable = false, insertable = false, updatable = false)
	private Instant createdAt;
}
