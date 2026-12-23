package com.dobong.dobong.auth;

import com.dobong.dobong.auth.dto.LoginResponse;
import com.dobong.dobong.auth.dto.SignupRequest;
import com.dobong.dobong.common.ApiException;
import com.dobong.dobong.common.FixedWindowRateLimiter;
import com.dobong.dobong.common.PhoneNumbers;
import com.dobong.dobong.privacy.PrivacyPolicyService;
import com.dobong.dobong.user.MeResponse;
import com.dobong.dobong.user.User;
import com.dobong.dobong.user.UserRepository;
import java.time.Clock;
import java.time.Instant;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 회원가입(F-0101), 로그인·로그아웃(F-0102)
 * 가입 시 동의한 처리방침 버전 저장(F-0103)
 *
 * 로그인은 아이디 + 비밀번호. 전화번호는 중복 가입 방지용 식별자로만 사용 (2차 회의 11/17)
 * 로그인 실패 문구는 하나뿐 (어느 쪽이 틀렸는지 알려 주지 않음).
 * 없는 아이디여도 BCrypt 비교를 한 번 해서 응답 시간으로 가입 여부를 알아낼 수 없게 함.
 * 로그에는 비밀번호, 토큰, 아이디, 전화번호 원문을 남기지 않음.
 */
@Slf4j
@Service
public class AuthService {

	static final String INVALID_CREDENTIALS = "아이디 또는 비밀번호가 올바르지 않습니다.";
	// V10의 아이디 UNIQUE 제약 이름. 동시 가입으로 DB에서 막혔을 때 아이디 중복인지 구분
	static final String LOGIN_ID_UNIQUE_CONSTRAINT = "users_login_id_key";

	private final UserRepository userRepository;
	private final PasswordEncoder passwordEncoder;
	private final SessionService sessionService;
	private final PrivacyPolicyService privacyPolicyService;
	private final AuthProperties authProperties;
	private final Clock clock;
	private final FixedWindowRateLimiter signupLimiter;
	private final FixedWindowRateLimiter loginFailureLimiter;
	// 없는 아이디일 때 비교용 해시. 응답 시간을 있는 아이디와 비슷하게 맞춤
	private final String dummyHash;

	public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder, SessionService sessionService,
			PrivacyPolicyService privacyPolicyService, SignupProperties signupProperties,
			AuthProperties authProperties, Clock clock) {
		this.userRepository = userRepository;
		this.passwordEncoder = passwordEncoder;
		this.sessionService = sessionService;
		this.privacyPolicyService = privacyPolicyService;
		this.authProperties = authProperties;
		this.clock = clock;
		this.signupLimiter = new FixedWindowRateLimiter(signupProperties.ipLimit(), signupProperties.ipWindow(), clock);
		this.loginFailureLimiter = new FixedWindowRateLimiter(
				authProperties.ipFailureLimit(), authProperties.ipFailureWindow(), clock);
		this.dummyHash = passwordEncoder.encode("dummy-password-for-timing-0");
	}

	// [F-0101] 회원가입. 가입 직후 바로 로그인된 상태로 응답 (로그인 상태 유지 기준)
	@Transactional
	public LoginResponse signup(SignupRequest request, String clientIp) {
		// 가입 여부를 하나씩 확인해 보는 것도 막기 위해 중복 확인보다 먼저
		if (!signupLimiter.tryAcquire(clientIp)) {
			throw ApiException.tooManyRequests("TOO_MANY_REQUESTS", "요청이 너무 많습니다. 잠시 후 다시 시도해 주세요.");
		}

		String loginId = LoginIds.normalizeAndValidate(request.loginId());
		String phone = PhoneNumbers.normalizeOrNull(request.phone());
		if (phone == null) {
			throw ApiException.badRequest("INVALID_PHONE", "휴대폰 번호 형식이 올바르지 않습니다.");
		}
		PasswordPolicy.validate(request.password(), phone);

		// 둘 다 이미 있으면 아이디 오류를 먼저 (아이디는 바꿔서 다시 시도할 수 있음)
		if (userRepository.existsByLoginId(loginId)) {
			throw loginIdTaken();
		}
		if (userRepository.existsByPhone(phone)) {
			throw alreadyRegistered();
		}

		// 화면에 보여 준 동의문이 현재 버전인지 확인 (예전 문안에 동의한 것으로 기록되지 않게)
		int consentFormVersion = privacyPolicyService.currentConsentFormVersion();
		if (request.consentFormVersion() != consentFormVersion) {
			throw ApiException.conflict("PRIVACY_POLICY_OUTDATED",
					"개인정보 수집·이용 동의문이 바뀌었습니다. 다시 확인하고 동의해 주세요.");
		}

		// 만 19세 이상 확인, 대출자번호는 필수 (동의문 2번, V23). 요청 검사에서 먼저 400, 여기는 한 번 더 확인
		if (!Boolean.TRUE.equals(request.adultConfirmed())) {
			throw ApiException.badRequest("INVALID_INPUT", "만 19세 이상만 가입할 수 있습니다.");
		}
		if (request.loanMemberNo() == null || request.loanMemberNo().isBlank()) {
			throw ApiException.badRequest("INVALID_INPUT", "대출회원번호를 입력해 주세요.");
		}
		String loanMemberNo = request.loanMemberNo().strip();
		boolean reminderAgreed = Boolean.TRUE.equals(request.reminderAgreed());
		User user = User.create(loginId, request.name().strip(), phone, passwordEncoder.encode(request.password()),
				loanMemberNo, reminderAgreed, consentFormVersion, clock.instant());
		try {
			userRepository.saveAndFlush(user);
		} catch (DataIntegrityViolationException e) {
			// 위의 중복 확인 직후 같은 아이디나 번호로 동시에 가입한 경우, DB의 UNIQUE가 막는다
			throw isLoginIdConflict(e) ? loginIdTaken() : alreadyRegistered();
		}

		log.info("회원가입 userId={} phone={}", user.getId(), PhoneNumbers.mask(phone));
		return loginResponse(user, sessionService.issue(user.getId(), true));
	}

	//[F-0102] 로그인. 실패 기록(실패 횟수 증가)이 예외 때문에 롤백되지 않도록 noRollbackFor 지정.
	@Transactional(noRollbackFor = ApiException.class)
	public LoginResponse login(String rawLoginId, String password, boolean rememberMe, String clientIp) {
		if (loginFailureLimiter.isBlocked(clientIp)) {
			throw ApiException.tooManyRequests("TOO_MANY_REQUESTS", "로그인 시도가 너무 많습니다. 잠시 후 다시 시도해 주세요.");
		}
		Instant now = clock.instant();
		String loginId = LoginIds.normalizeForLookup(rawLoginId);
		User user = loginId.isEmpty() ? null : userRepository.findByLoginId(loginId).orElse(null);

		if (user == null) {
			passwordEncoder.matches(password, dummyHash); // 응답 시간 맞추기
			loginFailureLimiter.record(clientIp);
			throw invalidCredentials();
		}
		if (user.isLocked(now)) {
			throw accountLocked(authProperties);
		}
		if (!passwordEncoder.matches(password, user.getPasswordHash())) {
			userRepository.recordLoginFailure(user.getId(), now, authProperties.maxFailedAttempts(),
					now.plus(authProperties.lockDuration()));
			loginFailureLimiter.record(clientIp);
			log.info("로그인 실패 userId={}", user.getId());
			throw invalidCredentials();
		}

		// 임시 비밀번호가 만료됨 (F-0105). 비밀번호가 맞을 때만 알려 줌 (틀리면 위에서 평소처럼 401)
		if (user.isTempPasswordExpired(now)) {
			throw ApiException.unauthorized("TEMP_PASSWORD_EXPIRED", "임시 비밀번호가 만료되었습니다. 도서관에 다시 문의해 주세요.");
		}

		if (user.hasLoginFailures()) {
			userRepository.resetLoginFailures(user.getId());
		}
		log.info("로그인 userId={} rememberMe={} temporary={}", user.getId(), rememberMe, user.isMustChangePassword());
		// 임시 비밀번호로 로그인하면 비밀번호 변경 전용 세션 (F-0105)
		SessionService.IssuedSession session = user.isMustChangePassword()
				? sessionService.issueForPasswordChange(user.getId(), rememberMe)
				: sessionService.issue(user.getId(), rememberMe);
		return loginResponse(user, session);
	}

	// [F-0102] 로그아웃. 이 토큰(세션)만 무효로 만듦
	public void logout(AuthPrincipal principal) {
		sessionService.revoke(principal.sessionId());
	}

	// 비밀번호를 여러 번 틀려 잠긴 계정 (로그인, 비밀번호 변경에서 같은 문구)
	public static ApiException accountLocked(AuthProperties properties) {
		return ApiException.tooManyRequests("ACCOUNT_LOCKED", "비밀번호를 여러 번 틀려 로그인이 잠시 막혔습니다. "
				+ properties.lockDuration().toMinutes() + "분 뒤에 다시 시도하거나 도서관에 문의해 주세요.");
	}

	private static LoginResponse loginResponse(User user, SessionService.IssuedSession session) {
		return new LoginResponse(session.token(), session.expiresAt(), MeResponse.from(user));
	}

	private static ApiException invalidCredentials() {
		return ApiException.unauthorized("INVALID_CREDENTIALS", INVALID_CREDENTIALS);
	}

	private static boolean isLoginIdConflict(DataIntegrityViolationException e) {
		String message = NestedExceptionUtils.getMostSpecificCause(e).getMessage();
		return message != null && message.contains(LOGIN_ID_UNIQUE_CONSTRAINT);
	}

	private static ApiException loginIdTaken() {
		return ApiException.conflict("LOGIN_ID_TAKEN", "이미 사용 중인 아이디입니다. 다른 아이디를 입력해 주세요.");
	}

	private static ApiException alreadyRegistered() {
		return ApiException.conflict("PHONE_ALREADY_REGISTERED", "이미 가입된 전화번호입니다. 로그인해 주세요.");
	}
}
