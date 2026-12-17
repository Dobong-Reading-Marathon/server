package com.dobong.dobong.admin;

/**
 * 요청을 보낸 관리자. 관리자 컨트롤러에서 @AuthenticationPrincipal AdminPrincipal admin 으로 받음.
 *
 * /api/admin/** 주소에서만 채워짐. 참가자 API에서는 AuthPrincipal 사용.
 * 승인자(approved_by), 심사자(reviewed_by)를 저장할 때 adminId 사용.
 *
 * @param adminId                admins.id
 * @param sessionId              admin_sessions.id (로그아웃할 때 사용)
 * @param superAdmin             최고 관리자인지 (V13). 요청마다 DB 값으로 채움
 * @param passwordChangeRequired 임시 비밀번호 상태인지 (V13). true면 비밀번호 변경 전용 권한
 */
public record AdminPrincipal(Long adminId, Long sessionId, boolean superAdmin, boolean passwordChangeRequired) {

	public AdminPrincipal(Long adminId, Long sessionId) {
		this(adminId, sessionId, false, false);
	}
}
