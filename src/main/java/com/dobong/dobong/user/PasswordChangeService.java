package com.dobong.dobong.user;

import com.dobong.dobong.auth.AuthPrincipal;
import com.dobong.dobong.auth.AuthProperties;
import com.dobong.dobong.auth.AuthService;
import com.dobong.dobong.auth.PasswordPolicy;
import com.dobong.dobong.auth.SessionService;
import com.dobong.dobong.common.ApiException;
import java.time.Clock;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * [F-0105] 참가자 비밀번호 변경
 *
 * - 임시 비밀번호로 로그인한 뒤 변경, 평소 변경 모두 이 기능
 * - 현재 비밀번호를 확인. 틀리면 로그인 실패로 셈 (5번이면 잠금). 로그인된 휴대폰을 잠깐 빌린 사람이 바꾸는 것을 막음
 * - 새 비밀번호는 가입과 같은 규칙, 지금 비밀번호와 달라야 함
 * - 바꾸면 지금 기기는 로그인 유지(일반 세션으로), 다른 기기는 로그아웃
 * - 실패 기록이 예외 때문에 롤백되지 않게 noRollbackFor
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PasswordChangeService {

	private final UserRepository userRepository;
	private final PasswordEncoder passwordEncoder;
	private final SessionService sessionService;
	private final AuthProperties authProperties;
	private final Clock clock;

	@Transactional(noRollbackFor = ApiException.class)
	public void change(AuthPrincipal principal, String currentPassword, String newPassword) {
		User user = userRepository.findById(principal.userId())
				.orElseThrow(() -> ApiException.unauthorized("UNAUTHORIZED", "로그인이 필요합니다."));
		Instant now = clock.instant();

		if (user.isLocked(now)) {
			throw AuthService.accountLocked(authProperties);
		}
		if (!passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
			userRepository.recordLoginFailure(user.getId(), now, authProperties.maxFailedAttempts(),
					now.plus(authProperties.lockDuration()));
			log.info("비밀번호 변경 실패 (현재 비밀번호 틀림) userId={}", user.getId());
			throw ApiException.badRequest("WRONG_CURRENT_PASSWORD", "현재 비밀번호가 올바르지 않습니다.");
		}
		// 임시 비밀번호가 만료된 뒤에는 그 비밀번호로 바꿀 수 없음 (로그인과 같은 기준)
		if (user.isTempPasswordExpired(now)) {
			throw ApiException.unauthorized("TEMP_PASSWORD_EXPIRED", "임시 비밀번호가 만료되었습니다. 도서관에 다시 문의해 주세요.");
		}
		if (passwordEncoder.matches(newPassword, user.getPasswordHash())) {
			throw ApiException.badRequest("SAME_PASSWORD", "지금과 다른 비밀번호를 입력해 주세요.");
		}
		PasswordPolicy.validate(newPassword, user.getPhone());

		user.changePassword(passwordEncoder.encode(newPassword));
		userRepository.saveAndFlush(user);
		if (user.hasLoginFailures()) {
			userRepository.resetLoginFailures(user.getId());
		}
		sessionService.keepOnlyAfterPasswordChange(user.getId(), principal.sessionId());
		log.info("비밀번호 변경 userId={}", user.getId());
	}
}
