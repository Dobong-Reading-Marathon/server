package com.dobong.dobong.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 참가자 비밀번호 변경 요청 (F-0105)
 *
 * 새 비밀번호 규칙은 서비스에서 검사 (PasswordPolicy). toString은 비밀번호를 가림
 */
public record PasswordChangeRequest(
		@NotBlank(message = "현재 비밀번호를 입력해 주세요.")
		@Size(max = 100, message = "현재 비밀번호가 올바르지 않습니다.")
		String currentPassword,

		@NotBlank(message = "새 비밀번호를 입력해 주세요.")
		@Size(max = 100, message = "비밀번호는 64자 이하로 입력해 주세요.")
		String newPassword
) {

	@Override
	public String toString() {
		return "PasswordChangeRequest[currentPassword=***, newPassword=***]";
	}
}
