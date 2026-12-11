package com.dobong.dobong.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 아이디 찾기 요청
 *
 * toString은 이름, 전화번호가 로그에 찍히지 않게 가림.
 */
public record FindLoginIdRequest(
		@NotBlank(message = "이름을 입력해 주세요.")
		@Size(max = 50, message = "이름은 50자 이하로 입력해 주세요.")
		String name,

		@NotBlank(message = "전화번호를 입력해 주세요.")
		@Size(max = 20, message = "전화번호 형식이 올바르지 않습니다.")
		String phone
) {

	@Override
	public String toString() {
		return "FindLoginIdRequest[name=***, phone=***]";
	}
}
