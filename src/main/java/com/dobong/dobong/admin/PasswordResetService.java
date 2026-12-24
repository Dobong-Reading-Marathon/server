package com.dobong.dobong.admin;

import com.dobong.dobong.admin.dto.PasswordResetResponse;
import com.dobong.dobong.auth.PasswordPolicy;
import com.dobong.dobong.auth.SessionService;
import com.dobong.dobong.auth.TemporaryPasswords;
import com.dobong.dobong.common.ApiException;
import com.dobong.dobong.common.PersonNames;
import com.dobong.dobong.common.PhoneNumbers;
import com.dobong.dobong.user.User;
import com.dobong.dobong.user.UserRepository;
import java.time.Clock;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * [F-0105] 관리자 비밀번호 초기화
 *
 * - 참가자를 전화번호 + 이름으로 찾음. 이름까지 맞아야 해서 번호를 잘못 넣어 다른 사람을 초기화하는 실수를 막음
 * - 임시 비밀번호: 관리자가 정하면 가입과 같은 규칙 검사, 비우면 서버가 무작위로 만듦
 * - 초기화하면 그 참가자의 모든 기기 로그아웃, 로그인 잠금 해제, 누가 언제 초기화했는지 기록
 * - 본인 확인(방문 시 신분증 등)은 관리자가 현장에서 함
 * - 로그에는 adminId, userId만 (이름, 전화번호, 임시 비밀번호는 남기지 않음)
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PasswordResetService {

	static final String NOT_FOUND_MESSAGE = "전화번호와 이름이 일치하는 참가자가 없습니다.";

	private final UserRepository userRepository;
	private final PasswordEncoder passwordEncoder;
	private final SessionService sessionService;
	private final PasswordResetProperties properties;
	private final Clock clock;

	@Transactional
	public PasswordResetResponse reset(Long adminId, String rawName, String rawPhone, String requestedPassword) {
		String phone = PhoneNumbers.normalizeOrNull(rawPhone);
		if (phone == null) {
			throw ApiException.badRequest("INVALID_PHONE", "휴대폰 번호 형식이 올바르지 않습니다.");
		}
		boolean direct = requestedPassword != null && !requestedPassword.isEmpty();
		// 직접 정한 값은 가입과 같은 규칙 (참가자를 찾기 전에 검사)
		String temporaryPassword = direct ? validated(requestedPassword, phone) : generate(phone);

		// 번호가 없는 경우와 이름이 다른 경우를 구분하지 않음
		User user = userRepository.findByPhone(phone)
				.filter(u -> PersonNames.same(u.getName(), rawName))
				.orElseThrow(() -> ApiException.notFound("USER_NOT_FOUND", NOT_FOUND_MESSAGE));

		Instant now = clock.instant();
		Instant expiresAt = now.plus(properties.tempPasswordValidity());
		user.resetPassword(passwordEncoder.encode(temporaryPassword), expiresAt, adminId, now);
		userRepository.saveAndFlush(user);
		sessionService.revokeAllForUser(user.getId());

		log.info("비밀번호 초기화 adminId={} userId={} direct={}", adminId, user.getId(), direct);
		return new PasswordResetResponse(user.getId(), user.getLoginId(), user.getName(), temporaryPassword, expiresAt);
	}

	private static String validated(String password, String phone) {
		PasswordPolicy.validate(password, phone);
		return password;
	}

	// 무작위 값도 규칙을 한 번 더 확인. 아주 드물게 전화번호 뒤 8자리와 겹치면 다시 만듦
	public static String generate(String phone) {
		for (int i = 0; i < 20; i++) {
			String candidate = TemporaryPasswords.generate();
			try {
				PasswordPolicy.validate(candidate, phone);
				return candidate;
			} catch (ApiException ignored) {
				// 다시 만듦
			}
		}
		throw new IllegalStateException("임시 비밀번호를 만들지 못했습니다.");
	}
}
