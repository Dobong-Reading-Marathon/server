package com.dobong.dobong.admin;

/**
 * 관리자 권한 (admins.role, V13)
 *
 * - SUPER: 최고 관리자. 관리자 계정 추가·사용 중지·비밀번호 초기화 가능
 * - STAFF: 일반 관리자. 관리자 계정 관리 외의 관리자 기능
 */
public enum AdminRole {
	SUPER,
	STAFF
}
