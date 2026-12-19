package com.dobong.dobong.user;

import com.dobong.dobong.auth.AuthPrincipal;
import com.dobong.dobong.auth.AuthProperties;
import com.dobong.dobong.auth.AuthService;
import com.dobong.dobong.common.ApiException;
import com.dobong.dobong.common.PersonNames;
import com.dobong.dobong.common.PhoneNumbers;
import java.time.Clock;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 회원 탈퇴 (이슈 10)
 *
 * - 본인: 현재 비밀번호 확인. 틀리면 로그인 실패로 셈 (5번이면 잠금). 임시 비밀번호 상태는 SecurityConfig에서 403
 * - 관리자 대리: 서면·전화 등으로 요청받은 경우. 이름 + 전화번호가 모두 맞아야 처리
 * - 회원, 참가 신청, 등록 도서, 독서기록, 로그인 세션을 모두 파기하고 개인정보 없는 파기 기록을 남김
 * - 되돌릴 수 없음. 같은 전화번호·아이디로 바로 다시 가입 가능
 * - 로그에는 userId, adminId, 건수만
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserWithdrawalService {

	private final UserRepository userRepository;
	private final UserPurgeRepository purgeRepository;
	private final PasswordEncoder passwordEncoder;
	private final AuthProperties authProperties;
	private final Clock clock;

	// 본인 탈퇴. 비밀번호가 틀린 경우 실패 기록이 롤백되지 않게 noRollbackFor
	@Transactional(noRollbackFor = ApiException.class)
	public void withdrawSelf(AuthPrincipal principal, String password) {
		User user = userRepository.findById(principal.userId())
				.orElseThrow(() -> ApiException.unauthorized("UNAUTHORIZED", "로그인이 필요합니다."));
		Instant now = clock.instant();

		if (user.isLocked(now)) {
			throw AuthService.accountLocked(authProperties);
		}
		if (!passwordEncoder.matches(password, user.getPasswordHash())) {
			userRepository.recordLoginFailure(user.getId(), now, authProperties.maxFailedAttempts(),
					now.plus(authProperties.lockDuration()));
			log.info("회원 탈퇴 실패 (비밀번호 틀림) userId={}", user.getId());
			throw ApiException.badRequest("WRONG_CURRENT_PASSWORD", "비밀번호가 올바르지 않습니다.");
		}

		UserPurgeRepository.PurgeResult result = purgeRepository.purge(user.getId());
		purgeRepository.recordWithdrawal(user.getId(), "SELF", null, result);
		log.info("회원 탈퇴 (본인) userId={} enrollments={} readingLogs={}", user.getId(), result.enrollments(),
				result.readingLogs());
	}

	// 관리자 대리 탈퇴
	@Transactional
	public void withdrawByAdmin(Long adminId, String name, String rawPhone) {
		String phone = PhoneNumbers.normalizeOrNull(rawPhone);
		if (phone == null) {
			throw ApiException.badRequest("INVALID_PHONE", "휴대폰 번호 형식이 올바르지 않습니다.");
		}
		User user = userRepository.findByPhone(phone)
				.filter(u -> PersonNames.same(u.getName(), name))
				.orElseThrow(() -> ApiException.notFound("USER_NOT_FOUND", "전화번호와 이름이 일치하는 참가자가 없습니다."));

		UserPurgeRepository.PurgeResult result = purgeRepository.purge(user.getId());
		purgeRepository.recordWithdrawal(user.getId(), "ADMIN", adminId, result);
		log.info("회원 탈퇴 (관리자) adminId={} userId={} enrollments={} readingLogs={}", adminId, user.getId(),
				result.enrollments(), result.readingLogs());
	}
}
