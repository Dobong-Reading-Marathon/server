package com.dobong.dobong.user;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 참가자 회원
 *
 * 비밀번호는 접두사 없는 BCrypt 해시로만 저장. 원문은 어디에도 저장하거나 로그로 남기지 않음.
 */
@Entity
@Table(name = "users")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class User {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	// 로그인 아이디. 소문자로 정리한 값 (LoginIds, V10)
	@Column(name = "login_id", nullable = false, length = 20, unique = true)
	private String loginId;

	@Column(nullable = false, length = 50)
	private String name;

	// 숫자만 저장 (예: 01012345678). 참가자 식별용: 중복 가입 방지, 관리자 검색. 로그인에는 쓰지 않음
	@Column(nullable = false, length = 20, unique = true)
	private String phone;

	@Column(name = "password_hash", nullable = false)
	private String passwordHash;

	@Column(name = "loan_member_no", length = 30)
	private String loanMemberNo;

	@Column(name = "privacy_agreed_at", nullable = false)
	private Instant privacyAgreedAt;

	// 동의한 개인정보 수집·이용 동의문 버전 (consent_forms.version). 칸 이름은 V8 그대로
	@Column(name = "privacy_agreed_version", nullable = false)
	private Integer privacyAgreedVersion;

	// 동의문 1번의 선택항목(대출자번호) 동의 일시 (V14). 2번부터 대출자번호가 필수항목이라 새 가입자는 null
	@Column(name = "optional_agreed_at")
	private Instant optionalAgreedAt;

	// "만 19세 이상입니다" 확인 시각 (V23). 그 전 가입자는 null
	@Column(name = "adult_confirmed_at")
	private Instant adultConfirmedAt;

	// 독서 독려 알림 수신 동의 시각. null이면 동의 안 함 (V2 기준)
	@Column(name = "reminder_agreed_at")
	private Instant reminderAgreedAt;

	// 관리자가 임시 비밀번호로 초기화했을 때 true. 참가자가 비밀번호를 바꾸면 false (F-0105)
	@Column(name = "must_change_password", nullable = false)
	private boolean mustChangePassword;

	// 임시 비밀번호 만료 시각. 임시 비밀번호 상태가 아니면 null (F-0105, V12)
	@Column(name = "temp_password_expires_at")
	private Instant tempPasswordExpiresAt;

	// 마지막으로 비밀번호를 초기화한 시각과 관리자 admins.id (F-0105, V12)
	@Column(name = "password_reset_at")
	private Instant passwordResetAt;

	@Column(name = "password_reset_by")
	private Long passwordResetBy;

	// 연속 로그인 실패 횟수. 성공하면 0 (V4)
	@Column(name = "failed_login_count", nullable = false)
	private int failedLoginCount;

	// 이 시각까지 로그인 잠금. null이면 잠기지 않음 (V4)
	@Column(name = "locked_until")
	private Instant lockedUntil;

	// 방문 신청서로 회원을 만든 관리자 (V25, F-0805). 본인 가입이면 null
	@Column(name = "registered_by_admin_id")
	private Long registeredByAdminId;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	/**
	 * 회원가입
	 *
	 * loginId는 LoginIds로 정리한 값, phone은 PhoneNumbers로 정리한 값, passwordHash는 이미 해시한 값을 넣음.
	 * reminderAgreed가 true면 알림 동의 시각을 now로 남김.
	 * consentFormVersion은 동의한 수집·이용 동의문 버전 (현재 버전).
	 * 대출자번호는 필수항목, 만 19세 이상 확인은 서비스에서 먼저 확인함. 확인 시각을 now로 남김 (V23)
	 */
	public static User create(String loginId, String name, String phone, String passwordHash, String loanMemberNo,
			boolean reminderAgreed, int consentFormVersion, Instant now) {
		User user = new User();
		user.loginId = loginId;
		user.name = name;
		user.phone = phone;
		user.passwordHash = passwordHash;
		user.loanMemberNo = loanMemberNo;
		user.privacyAgreedAt = now;
		user.privacyAgreedVersion = consentFormVersion;
		user.adultConfirmedAt = now;
		user.reminderAgreedAt = reminderAgreed ? now : null;
		user.mustChangePassword = false;
		user.failedLoginCount = 0;
		user.createdAt = now;
		user.updatedAt = now;
		return user;
	}

	/**
	 * 관리자가 방문 신청서로 회원 생성 (F-0805)
	 *
	 * - 서면 동의·만 19세 이상 확인은 관리자가 했고, 시각은 등록 시각으로 남김 (create와 같음)
	 * - 임시 비밀번호 상태로 만듦. 첫 로그인 때 비밀번호를 바꿔야 하고 tempPasswordExpiresAt이 지나면 로그인 불가
	 * - 알림 동의는 받지 않음 (본인이 앱에서 켤 수 있음)
	 */
	public static User createByAdmin(String loginId, String name, String phone, String temporaryPasswordHash,
			String loanMemberNo, int consentFormVersion, Instant tempPasswordExpiresAt, Long adminId, Instant now) {
		User user = create(loginId, name, phone, temporaryPasswordHash, loanMemberNo, false, consentFormVersion, now);
		user.mustChangePassword = true;
		user.tempPasswordExpiresAt = tempPasswordExpiresAt;
		user.registeredByAdminId = adminId;
		return user;
	}

	/**
	 * 기존 회원을 관리자가 방문 신청으로 참가 등록할 때 (F-0805)
	 *
	 * - 성인 확인 기록이 없으면(V23 전 가입) 관리자 확인 시각을 남김
	 * - 대출회원번호가 없으면 신청서 값으로 채움. 이미 있으면 바꾸지 않음
	 */
	public void completeByAdmin(String loanMemberNo, Instant now) {
		if (this.adultConfirmedAt == null) {
			this.adultConfirmedAt = now;
		}
		if (this.loanMemberNo == null && loanMemberNo != null) {
			this.loanMemberNo = loanMemberNo;
		}
	}

	/**
	 * 관리자가 임시 비밀번호로 초기화 (F-0105)
	 * - 임시 비밀번호 상태, 만료 시각, 초기화한 관리자·시각 기록
	 * - 로그인 실패 횟수와 잠금 해제 (임시 비밀번호로 바로 로그인할 수 있게)
	 */
	public void resetPassword(String temporaryPasswordHash, Instant expiresAt, Long adminId, Instant now) {
		this.passwordHash = temporaryPasswordHash;
		this.mustChangePassword = true;
		this.tempPasswordExpiresAt = expiresAt;
		this.passwordResetAt = now;
		this.passwordResetBy = adminId;
		this.failedLoginCount = 0;
		this.lockedUntil = null;
	}

	// 참가자가 새 비밀번호로 변경. 임시 비밀번호 상태 해제
	public void changePassword(String newPasswordHash) {
		this.passwordHash = newPasswordHash;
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

	@PreUpdate
	void touchUpdatedAt() {
		this.updatedAt = Instant.now();
	}
}
