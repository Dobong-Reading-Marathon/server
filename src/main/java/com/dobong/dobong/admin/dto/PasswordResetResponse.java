package com.dobong.dobong.admin.dto;

import java.time.Instant;

/**
 * 관리자 비밀번호 초기화 응답 (F-0105)
 *
 * 임시 비밀번호는 이 응답에서만 볼 수 있음 (DB에는 해시만). 관리자 화면은 보여 주기만 하고 저장하지 않음
 *
 * @param userId            users.id
 * @param loginId           로그인 아이디. 비밀번호와 함께 아이디도 안내할 수 있게
 * @param name              참가자 이름 (맞는 사람인지 다시 확인용)
 * @param temporaryPassword 임시 비밀번호
 * @param expiresAt         임시 비밀번호 만료 시각
 */
public record PasswordResetResponse(Long userId, String loginId, String name, String temporaryPassword,
		Instant expiresAt) {

	@Override
	public String toString() {
		return "PasswordResetResponse[userId=" + userId + ", loginId=***, name=***, temporaryPassword=***, expiresAt="
				+ expiresAt + "]";
	}
}
