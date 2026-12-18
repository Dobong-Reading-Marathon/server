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
 * 개인정보 처리방침 전문 버전 (privacy_policies 테이블, V14)
 *
 * - 도서관이 공개하는 문서. 동의 대상이 아님
 * - content는 블록 배열 JSON (DB가 배열인지 검사). 서버는 해석하지 않고 그대로 내려줌
 * - Flyway로만 추가. 이 엔티티로 INSERT·UPDATE하지 않음
 */
@Entity
@Table(name = "privacy_policies")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PrivacyPolicy {

	@Id
	private Integer version;

	// 시행일 (문서에 적힌 날짜)
	@Column(name = "effective_from", nullable = false)
	private LocalDate effectiveFrom;

	@Column(nullable = false, columnDefinition = "TEXT")
	private String content;

	@Column(name = "created_at", nullable = false, insertable = false, updatable = false)
	private Instant createdAt;
}
