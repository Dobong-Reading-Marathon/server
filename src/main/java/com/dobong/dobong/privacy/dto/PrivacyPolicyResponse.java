package com.dobong.dobong.privacy.dto;

import com.fasterxml.jackson.annotation.JsonRawValue;
import java.time.LocalDate;

/**
 * 개인정보 처리방침 전문
 *
 * @param version       처리방침 버전
 * @param effectiveFrom 시행일
 * @param inEffect      시행 중이면 true. 서비스 시작 전이라 시행 전 버전을 보여 주는 경우 false
 * @param blocks        블록 배열 (DB에 저장된 JSON 그대로). 글자는 HTML로 넣지 말고 텍스트로 표시
 */
public record PrivacyPolicyResponse(int version, LocalDate effectiveFrom, boolean inEffect,
		@JsonRawValue String blocks) {
}
