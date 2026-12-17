package com.dobong.dobong.admin;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 관리자 계정 (admins 테이블)
 *
 * - 첫 관리자는 InitialAdminCreator(환경변수), 그 뒤로는 최고 관리자가 추가 (create)
 * - 비밀번호는 접두사 없는 BCrypt 해시로만 저장
 * - 지우지 않고 사용 중지 (승인·심사·초기화 기록이 admins.id를 참조)
 */
@Entity
@Table(name = "admins")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Admin {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "login_id", nullable = false, length = 50, unique = true)
	private String loginId;

	@Column(name = "password_hash", nullable = false)
	private String passwordHash;

	@Column(nullable = false, length = 50)
	private String name;

	// 연속 로그인 실패 횟수. 성공하면 0 (V7)
	@Column(name = "failed_login_count", nullable = false)
	private int failedLoginCount;

	// 이 시각까지 로그인 잠금. null이면 잠기지 않음 (V7)
	@Column(name = "locked_until")
	private Instant lockedUntil;

	@Column(name = "created_at", nullable = false, insertable = false, updatable = false)
	private Instant createdAt;

	// 최고 관리자 / 일반 관리자 (V13)
	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 10)
	private AdminRole role = AdminRole.STAFF;

	// 임시 비밀번호 상태. true면 비밀번호를 바꾸기 전까지 변경 전용 (V13)
	@Column(name = "must_change_password", nullable = false)
	private boolean mustChangePassword;

	// 임시 비밀번호 만료 시각. 환경변수로 만든 첫 관리자는 null (만료 없음)
	@Column(name = "temp_password_expires_at")
	private Instant tempPasswordExpiresAt;

	// 이 계정을 만든 관리자 id. 환경변수로 만든 계정은 null
	@Column(name = "created_by", updatable = false)
	private Long createdBy;

	// 사용 중지 시각과 관리자 id. null이면 사용 중
	@Column(name = "disabled_at")
	private Instant disabledAt;

	@Column(name = "disabled_by")
	private Long disabledBy;

	// 마지막 로그인 시각 (AdminRepository.updateLastLoginAt으로만 바꿈)
	@Column(name = "last_login_at", insertable = false, updatable = false)
	private Instant lastLoginAt;

	/**
	 * 최고 관리자가 새 관리자 계정을 만듦
	 *
	 * 임시 비밀번호 상태로 만들어 첫 로그인 때 반드시 바꾸게 함
	 */
	public static Admin create(String loginId, String name, AdminRole role, String temporaryPasswordHash,
			Instant tempPasswordExpiresAt, Long createdBy) {
		Admin a = new Admin();
		a.loginId = loginId;
		a.name = name;
		a.role = role;
		a.passwordHash = temporaryPasswordHash;
		a.mustChangePassword = true;
		a.tempPasswordExpiresAt = tempPasswordExpiresAt;
		a.createdBy = createdBy;
		return a;
	}

	public boolean isSuper() {
		return role == AdminRole.SUPER;
	}

	public boolean isActive() {
		return disabledAt == null;
	}

	public void disable(Long byAdminId, Instant now) {
		this.disabledAt = now;
		this.disabledBy = byAdminId;
	}

	public void enable() {
		this.disabledAt = null;
		this.disabledBy = null;
	}

	// 최고 관리자가 임시 비밀번호로 초기화. 잠금도 풀어 바로 로그인 가능
	public void resetPassword(String temporaryPasswordHash, Instant expiresAt) {
		this.passwordHash = temporaryPasswordHash;
		this.mustChangePassword = true;
		this.tempPasswordExpiresAt = expiresAt;
		this.failedLoginCount = 0;
		this.lockedUntil = null;
	}

	// 본인이 새 비밀번호로 바꿈. 임시 상태 해제
	public void changePassword(String passwordHash) {
		this.passwordHash = passwordHash;
		this.mustChangePassword = false;
		this.tempPasswordExpiresAt = null;
	}

	// 임시 비밀번호 상태인데 만료 시각이 지났는지
	public boolean isTempPasswordExpired(Instant now) {
		return mustChangePassword && tempPasswordExpiresAt != null && !tempPasswordExpiresAt.isAfter(now);
	}

	public boolean isLocked(Instant now) {
		return lockedUntil != null && lockedUntil.isAfter(now);
	}

	public boolean hasLoginFailures() {
		return failedLoginCount > 0 || lockedUntil != null;
	}
}
