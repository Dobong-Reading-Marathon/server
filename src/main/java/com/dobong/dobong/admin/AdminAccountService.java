package com.dobong.dobong.admin;

import com.dobong.dobong.admin.dto.AdminAccountResponse;
import com.dobong.dobong.admin.dto.AdminTemporaryPasswordResponse;
import com.dobong.dobong.auth.LoginIds;
import com.dobong.dobong.auth.PasswordPolicy;
import com.dobong.dobong.auth.TemporaryPasswords;
import com.dobong.dobong.common.ApiException;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 관리자 계정 관리 (최고 관리자만, SecurityConfig에서 ROLE_SUPER_ADMIN 확인)
 *
 * - 추가: 서버가 임시 비밀번호를 만들고 첫 로그인 때 반드시 바꾸게 함. 만든 사람은 실제 비밀번호를 모름
 * - 사용 중지: 지우지 않음 (승인·심사·초기화 기록이 admins.id를 참조). 중지하면 그 계정의 로그인 모두 해제
 * - 비밀번호 초기화: 관리자가 비밀번호를 잊었을 때. 임시 비밀번호, 기존 로그인 해제, 잠금 해제
 * - 자기 계정은 중지·초기화 불가. 사용 중인 최고 관리자가 0명이 되는 변경도 불가
 * - 로그에는 id만 (아이디, 이름, 임시 비밀번호는 남기지 않음)
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AdminAccountService {

	static final String NOT_FOUND_MESSAGE = "관리자 계정을 찾을 수 없습니다.";

	private final AdminRepository adminRepository;
	private final AdminSessionService sessionService;
	private final PasswordEncoder passwordEncoder;
	private final PasswordResetProperties passwordResetProperties;
	private final Clock clock;

	@Transactional(readOnly = true)
	public List<AdminAccountResponse> list() {
		return adminRepository.findAllByOrderByIdAsc().stream().map(AdminAccountResponse::from).toList();
	}

	@Transactional
	public AdminTemporaryPasswordResponse create(Long byAdminId, String rawLoginId, String rawName, AdminRole role) {
		String loginId = LoginIds.normalizeAndValidateFormat(rawLoginId);
		String name = rawName.strip();
		if (name.isEmpty()) {
			throw ApiException.badRequest("INVALID_INPUT", "이름을 입력해 주세요.");
		}
		if (adminRepository.existsByLoginId(loginId)) {
			throw duplicateLoginId();
		}

		String temporaryPassword = newTemporaryPassword();
		Instant expiresAt = clock.instant().plus(passwordResetProperties.tempPasswordValidity());
		Admin admin = Admin.create(loginId, name, role, passwordEncoder.encode(temporaryPassword), expiresAt, byAdminId);
		try {
			adminRepository.saveAndFlush(admin);
		} catch (DataIntegrityViolationException e) {
			// 동시에 같은 아이디로 만든 경우 (UNIQUE)
			throw duplicateLoginId();
		}

		log.info("관리자 계정 추가 byAdminId={} adminId={} role={}", byAdminId, admin.getId(), role);
		return new AdminTemporaryPasswordResponse(admin.getId(), loginId, name, role, temporaryPassword, expiresAt);
	}

	@Transactional
	public void disable(Long byAdminId, Long targetId) {
		if (byAdminId.equals(targetId)) {
			throw ApiException.badRequest("CANNOT_CHANGE_SELF", "자기 계정은 사용 중지할 수 없습니다.");
		}
		Admin target = find(targetId);
		if (!target.isActive()) {
			return; // 이미 중지됨. 같은 요청을 다시 보내도 같은 결과
		}
		if (target.isSuper()) {
			// 잠근 뒤 세어 동시에 중지해도 최고 관리자가 0명이 되지 않게
			List<Admin> supers = adminRepository.lockActiveByRole(AdminRole.SUPER);
			boolean onlyTarget = supers.stream().allMatch(a -> a.getId().equals(targetId));
			if (onlyTarget) {
				throw ApiException.conflict("LAST_SUPER_ADMIN", "사용 중인 최고 관리자가 1명 이상 있어야 합니다.");
			}
		}

		target.disable(byAdminId, clock.instant());
		adminRepository.saveAndFlush(target);
		sessionService.revokeAllForAdmin(targetId);
		log.info("관리자 계정 사용 중지 byAdminId={} adminId={}", byAdminId, targetId);
	}

	@Transactional
	public void enable(Long byAdminId, Long targetId) {
		Admin target = find(targetId);
		if (target.isActive()) {
			return;
		}
		target.enable();
		adminRepository.saveAndFlush(target);
		log.info("관리자 계정 다시 사용 byAdminId={} adminId={}", byAdminId, targetId);
	}

	@Transactional
	public AdminTemporaryPasswordResponse resetPassword(Long byAdminId, Long targetId) {
		if (byAdminId.equals(targetId)) {
			throw ApiException.badRequest("CANNOT_CHANGE_SELF", "자기 비밀번호는 내 정보에서 바꿔 주세요.");
		}
		Admin target = find(targetId);
		if (!target.isActive()) {
			throw ApiException.conflict("ADMIN_DISABLED", "사용 중지된 계정입니다. 먼저 다시 사용으로 바꿔 주세요.");
		}

		String temporaryPassword = newTemporaryPassword();
		Instant expiresAt = clock.instant().plus(passwordResetProperties.tempPasswordValidity());
		target.resetPassword(passwordEncoder.encode(temporaryPassword), expiresAt);
		adminRepository.saveAndFlush(target);
		sessionService.revokeAllForAdmin(targetId);

		log.info("관리자 비밀번호 초기화 byAdminId={} adminId={}", byAdminId, targetId);
		return new AdminTemporaryPasswordResponse(target.getId(), target.getLoginId(), target.getName(),
				target.getRole(), temporaryPassword, expiresAt);
	}

	private Admin find(Long id) {
		return adminRepository.findById(id)
				.orElseThrow(() -> ApiException.notFound("ADMIN_NOT_FOUND", NOT_FOUND_MESSAGE));
	}

	// 무작위 임시 비밀번호. 규칙을 한 번 더 확인 (TemporaryPasswords는 항상 통과하게 만들어짐)
	private static String newTemporaryPassword() {
		String password = TemporaryPasswords.generate();
		PasswordPolicy.validate(password, null);
		return password;
	}

	private static ApiException duplicateLoginId() {
		return ApiException.conflict("DUPLICATE_LOGIN_ID", "이미 사용 중인 아이디입니다.");
	}
}
