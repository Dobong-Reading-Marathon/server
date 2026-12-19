package com.dobong.dobong.admin.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 관리자 대리 탈퇴 요청. 이름과 전화번호가 모두 맞아야 처리
 */
public record UserWithdrawalRequest(
		@NotBlank(message = "이름을 입력해 주세요.")
		@Size(max = 50, message = "이름은 50자 이하로 입력해 주세요.")
		String name,

		@NotBlank(message = "전화번호를 입력해 주세요.")
		@Size(max = 20, message = "휴대폰 번호 형식이 올바르지 않습니다.")
		String phone
) {

	@Override
	public String toString() {
		return "UserWithdrawalRequest[name=***, phone=***]";
	}
}
