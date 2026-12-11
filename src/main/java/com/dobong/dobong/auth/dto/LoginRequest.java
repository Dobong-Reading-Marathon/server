package com.dobong.dobong.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 로그인 요청 (F-0102)
 * toString은 아이디, 비밀번호가 로그에 찍히지 않게 가림.
 *
 * @param rememberMe 로그인 상태 유지. 보내지 않으면 false (12시간)
 */
public record LoginRequest(
		// 대소문자 구분 없음 (소문자로 바꿔 조회)
		@NotBlank(message = "아이디를 입력해 주세요.")
		@Size(max = 50, message = "아이디 또는 비밀번호가 올바르지 않습니다.")
		String loginId,

		@NotBlank(message = "비밀번호를 입력해 주세요.")
		@Size(max = 100, message = "비밀번호가 너무 깁니다.")
		String password,

		Boolean rememberMe) {

	@Override
	public String toString() {
		return "LoginRequest[loginId=***, password=***, rememberMe=" + rememberMe + "]";
	}
}
