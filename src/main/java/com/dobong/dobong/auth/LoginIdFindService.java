package com.dobong.dobong.auth;

import com.dobong.dobong.auth.dto.FindLoginIdResponse;
import com.dobong.dobong.common.ApiException;
import com.dobong.dobong.common.FixedWindowRateLimiter;
import com.dobong.dobong.common.PhoneNumbers;
import com.dobong.dobong.user.User;
import com.dobong.dobong.user.UserRepository;
import java.text.Normalizer;
import java.time.Clock;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 아이디 찾기 (12/11 결정: 이름 + 전화번호로 일부를 가린 아이디만 보여 줌)
 *
 * - 아이디 전체는 보여 주지 않음. 이름과 번호를 아는 남이 아이디를 다 알게 되면 아이디 로그인으로 바꾼 의미가 약해짐
 * - 그래도 모르면 도서관 문의 (관리자 화면에는 아이디 전체가 보임)
 * - 이름이 틀린 경우와 가입되지 않은 번호는 같은 응답
 * - 같은 IP, 같은 전화번호 모두 횟수 제한. 성공·실패 상관없이 요청마다 셈
 * - 로그에는 userId만 남김 (이름, 전화번호, 아이디는 남기지 않음)
 */
@Slf4j
@Service
public class LoginIdFindService {

	static final String NOT_FOUND_MESSAGE = "입력하신 정보와 일치하는 회원이 없습니다.";
	static final int VISIBLE_LENGTH = 2;

	private final UserRepository userRepository;
	private final FixedWindowRateLimiter ipLimiter;
	private final FixedWindowRateLimiter phoneLimiter;

	public LoginIdFindService(UserRepository userRepository, LoginIdFindProperties properties, Clock clock) {
		this.userRepository = userRepository;
		this.ipLimiter = new FixedWindowRateLimiter(properties.ipLimit(), properties.ipWindow(), clock);
		this.phoneLimiter = new FixedWindowRateLimiter(properties.phoneLimit(), properties.phoneWindow(), clock);
	}

	@Transactional(readOnly = true)
	public FindLoginIdResponse find(String rawName, String rawPhone, String clientIp) {
		if (!ipLimiter.tryAcquire(clientIp)) {
			throw tooMany();
		}
		// 형식이 틀린 번호도 가입되지 않은 번호와 같은 응답 (형식 오류를 따로 알려 줄 이유가 없음)
		String phone = PhoneNumbers.normalizeOrNull(rawPhone);
		if (phone == null) {
			throw notFound();
		}
		if (!phoneLimiter.tryAcquire(phone)) {
			throw tooMany();
		}
		User user = userRepository.findByPhone(phone).orElse(null);
		if (user == null || !sameName(user.getName(), rawName)) {
			throw notFound();
		}
		log.info("아이디 찾기 userId={}", user.getId());
		return new FindLoginIdResponse(mask(user.getLoginId()));
	}

	/** 앞 2자만 보이고 나머지는 * (글자 수 유지). 아이디는 최소 4자라 항상 절반 이상 가려짐 */
	static String mask(String loginId) {
		if (loginId.length() <= VISIBLE_LENGTH) {
			return "*".repeat(loginId.length());
		}
		return loginId.substring(0, VISIBLE_LENGTH) + "*".repeat(loginId.length() - VISIBLE_LENGTH);
	}

	// 앞뒤 공백 무시. 한글은 기기마다 조합 방식(NFC/NFD)이 다를 수 있어 같은 형태로 맞춰 비교
	static boolean sameName(String saved, String input) {
		if (input == null) {
			return false;
		}
		return normalize(saved).equals(normalize(input));
	}

	private static String normalize(String name) {
		return Normalizer.normalize(name.strip(), Normalizer.Form.NFC);
	}

	private static ApiException notFound() {
		return ApiException.notFound("LOGIN_ID_NOT_FOUND", NOT_FOUND_MESSAGE);
	}

	private static ApiException tooMany() {
		return ApiException.tooManyRequests("TOO_MANY_REQUESTS", "요청이 너무 많습니다. 잠시 후 다시 시도해 주세요.");
	}
}
