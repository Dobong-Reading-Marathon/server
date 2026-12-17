package com.dobong.dobong.admin.dto;

import com.dobong.dobong.admin.Admin;
import com.dobong.dobong.admin.AdminRole;
import java.time.Instant;

/**
 * 관리자 계정 목록의 한 줄 (최고 관리자만 봄)
 *
 * 비밀번호 해시, 잠금 정보는 넣지 않음
 *
 * @param active             false면 사용 중지
 * @param mustChangePassword true면 아직 임시 비밀번호 상태 (첫 로그인 전이거나 초기화 뒤)
 * @param createdBy          만든 관리자 id. 환경변수로 만든 첫 관리자는 null
 * @param lastLoginAt        마지막 로그인 시각. 로그인한 적 없으면 null
 */
public record AdminAccountResponse(Long id, String loginId, String name, AdminRole role, boolean active,
		boolean mustChangePassword, Long createdBy, Instant createdAt, Instant disabledAt, Long disabledBy,
		Instant lastLoginAt) {

	public static AdminAccountResponse from(Admin a) {
		return new AdminAccountResponse(a.getId(), a.getLoginId(), a.getName(), a.getRole(), a.isActive(),
				a.isMustChangePassword(), a.getCreatedBy(), a.getCreatedAt(), a.getDisabledAt(), a.getDisabledBy(),
				a.getLastLoginAt());
	}
}
