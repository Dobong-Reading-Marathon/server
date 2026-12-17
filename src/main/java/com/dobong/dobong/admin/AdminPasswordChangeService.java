package com.dobong.dobong.admin;

import com.dobong.dobong.auth.AuthProperties;
import com.dobong.dobong.auth.PasswordPolicy;
import com.dobong.dobong.common.ApiException;
import java.time.Clock;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 내 관리자 비밀번호 변경
 *
 * - 임시 비밀번호로 로그인한 뒤 변경, 평소 변경 모두 이 기능 (참가자 PasswordChangeService와 같은 규칙)
 * - 현재 비밀번호 확인. 틀리면 로그인 실패로 셈 (5번이면 잠금)
 * - 새 비밀번호는 참가자와 같은 규칙, 지금 비밀번호와 달라야 함
 * - 바꾸면 지금 기기는 로그인 유지, 다른 기기는 로그아웃
 * - 실패 기록이 예외 때문에 롤백되지 않게 noRollbackFor
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AdminPasswordChangeService {

	private final AdminRepository adminRepository;
	private final AdminSessionService sessionService;
	private final PasswordEncoder passwordEncoder;
	private final AuthProperties authProperties;
	private final Clock clock;

	@Transactional(noRollbackFor = ApiException.class)
	public void change(AdminPrincipal principal, String currentPassword, String newPassword) {
		Admin admin = adminRepository.findById(principal.adminId())
				.filter(Admin::isActive)
				.orElseThrow(() -> ApiException.unauthorized("UNAUTHORIZED", "로그인이 필요합니다."));
		Instant now = clock.instant();

		if (admin.isLocked(now)) {
			throw AdminAuthService.accountLocked(authProperties);
		}
		if (!passwordEncoder.matches(currentPassword, admin.getPasswordHash())) {
			adminRepository.recordLoginFailure(admin.getId(), now, authProperties.maxFailedAttempts(),
					now.plus(authProperties.lockDuration()));
			log.info("관리자 비밀번호 변경 실패 (현재 비밀번호 틀림) adminId={}", admin.getId());
			throw ApiException.badRequest("WRONG_CURRENT_PASSWORD", "현재 비밀번호가 올바르지 않습니다.");
		}
		if (admin.isTempPasswordExpired(now)) {
			throw AdminAuthService.tempPasswordExpired();
		}
		if (passwordEncoder.matches(newPassword, admin.getPasswordHash())) {
			throw ApiException.badRequest("SAME_PASSWORD", "지금과 다른 비밀번호를 입력해 주세요.");
		}
		PasswordPolicy.validate(newPassword, null);

		admin.changePassword(passwordEncoder.encode(newPassword));
		adminRepository.saveAndFlush(admin);
		if (admin.hasLoginFailures()) {
			adminRepository.resetLoginFailures(admin.getId());
		}
		sessionService.revokeOthers(admin.getId(), principal.sessionId());
		log.info("관리자 비밀번호 변경 adminId={}", admin.getId());
	}
}
