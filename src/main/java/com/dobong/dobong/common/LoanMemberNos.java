package com.dobong.dobong.common;

/**
 * 대출회원번호 입력 규칙
 *
 * - 도서관 답변(2027-01-02): 기본 14자리 숫자, 다른 도서관은 자릿수가 다를 수 있음, 모든 도서관이 숫자만 씀
 * - 숫자만, 20자리 이하. 14자리로 고정하지 않음
 * - 새로 입력하는 값만 검사. 이미 저장된 값은 그대로 둠 (DB 제약 없음)
 * - 가입, 방문 접수 새 회원 등록, 기존 회원 참가 등록에서 같이 씀
 */
public final class LoanMemberNos {

	public static final int MAX_LENGTH = 20;

	// 빈 값은 @NotBlank 또는 서비스에서 따로 처리
	public static final String PATTERN = "^[0-9]*$";

	public static final String SIZE_MESSAGE = "대출회원번호는 20자리 이하로 입력해 주세요.";

	public static final String PATTERN_MESSAGE = "대출회원번호는 숫자만 입력해 주세요.";

	private LoanMemberNos() {
	}
}
