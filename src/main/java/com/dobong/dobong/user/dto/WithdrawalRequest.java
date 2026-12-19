package com.dobong.dobong.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 회원 탈퇴 요청 (본인)
 *
 * @param password 현재 비밀번호 (본인 확인)
 */
public record WithdrawalRequest(
		@NotBlank(message = "비밀번호를 입력해 주세요.")
		@Size(max = 128, message = "비밀번호가 올바르지 않습니다.")
		String password
) {

	@Override
	public String toString() {
		return "WithdrawalRequest[password=***]";
	}
}
