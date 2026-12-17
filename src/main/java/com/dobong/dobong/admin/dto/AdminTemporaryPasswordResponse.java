package com.dobong.dobong.admin.dto;

import com.dobong.dobong.admin.AdminRole;
import java.time.Instant;

/**
 * 관리자 계정 추가, 관리자 비밀번호 초기화 응답
 *
 * 임시 비밀번호는 이 응답에서만 볼 수 있음 (DB에는 해시만). 화면은 보여 주기만 하고 저장하지 않음
 *
 * @param temporaryPassword 임시 비밀번호. 첫 로그인 때 반드시 바꿔야 함
 * @param expiresAt         임시 비밀번호 만료 시각
 */
public record AdminTemporaryPasswordResponse(Long id, String loginId, String name, AdminRole role,
		String temporaryPassword, Instant expiresAt) {

	@Override
	public String toString() {
		return "AdminTemporaryPasswordResponse[id=" + id + ", loginId=***, name=***, role=" + role
				+ ", temporaryPassword=***, expiresAt=" + expiresAt + "]";
	}
}
