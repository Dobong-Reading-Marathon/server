package com.dobong.dobong.admin.dto;

import com.dobong.dobong.admin.AdminRole;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 관리자 계정 추가 요청
 *
 * 아이디 형식은 서비스에서 검사 (LoginIds). 비밀번호는 받지 않고 서버가 임시 비밀번호를 만듦
 *
 * @param role SUPER(최고 관리자) / STAFF(일반 관리자)
 */
public record AdminAccountCreateRequest(
		@NotBlank(message = "아이디를 입력해 주세요.")
		@Size(max = 50, message = "아이디는 20자 이하로 입력해 주세요.")
		String loginId,

		@NotBlank(message = "이름을 입력해 주세요.")
		@Size(max = 50, message = "이름은 50자 이하로 입력해 주세요.")
		String name,

		@NotNull(message = "권한을 골라 주세요.")
		AdminRole role
) {
}
