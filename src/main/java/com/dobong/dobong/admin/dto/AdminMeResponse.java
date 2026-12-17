package com.dobong.dobong.admin.dto;

import com.dobong.dobong.admin.Admin;
import com.dobong.dobong.admin.AdminRole;

/**
 * 로그인한 관리자 정보
 * 로그인 아이디는 화면에 필요 없어서 뺌.
 *
 * @param role               SUPER(최고 관리자) / STAFF(일반 관리자). 화면에서 관리자 계정 메뉴를 보여 줄지 정할 때
 * @param mustChangePassword true면 임시 비밀번호 상태. 비밀번호 변경 화면으로 보내야 함
 */
public record AdminMeResponse(Long id, String name, AdminRole role, boolean mustChangePassword) {

	public static AdminMeResponse from(Admin admin) {
		return new AdminMeResponse(admin.getId(), admin.getName(), admin.getRole(), admin.isMustChangePassword());
	}
}
