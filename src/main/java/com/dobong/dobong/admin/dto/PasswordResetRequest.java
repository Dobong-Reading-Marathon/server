package com.dobong.dobong.admin.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 관리자 비밀번호 초기화 요청 (F-0105)
 *
 * temporaryPassword를 비우면 서버가 무작위로 만듦. 넣으면 가입과 같은 비밀번호 규칙을 검사
 * toString은 이름, 전화번호, 임시 비밀번호가 로그에 찍히지 않게 가림
 */
public record PasswordResetRequest(
		@NotBlank(message = "이름을 입력해 주세요.")
		@Size(max = 50, message = "이름은 50자 이하로 입력해 주세요.")
		String name,

		@NotBlank(message = "전화번호를 입력해 주세요.")
		@Size(max = 20, message = "전화번호 형식이 올바르지 않습니다.")
		String phone,

		// 선택. 직접 정할 때만 입력
		@Size(max = 64, message = "비밀번호는 64자 이하로 입력해 주세요.")
		String temporaryPassword
) {

	@Override
	public String toString() {
		return "PasswordResetRequest[name=***, phone=***, temporaryPassword=***]";
	}
}
