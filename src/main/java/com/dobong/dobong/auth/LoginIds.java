package com.dobong.dobong.auth;

import com.dobong.dobong.common.ApiException;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 참가자 로그인 아이디 규칙
 *
 * - 영문 소문자로 시작, 영문 소문자·숫자·밑줄(_), 4~20자
 * - 대문자로 입력해도 소문자로 바꿔 저장·조회 (Hong123 = hong123)
 * - 관리자·도서관을 사칭할 수 있는 아이디는 금지
 * - DB 형식 검사(V10 users_login_id_format)와 같은 규칙
 */
public final class LoginIds {

	public static final int MIN_LENGTH = 4;
	public static final int MAX_LENGTH = 20;

	private static final Pattern ALLOWED = Pattern.compile("^[a-z0-9_]+$");

	// 그대로 쓰면 안 되는 아이디
	private static final Set<String> RESERVED = Set.of(
			"root", "test", "guest", "staff", "support", "help", "master", "operator", "webmaster",
			"null", "undefined", "api");

	// 이 말로 시작하는 아이디도 금지 (admin1, dobong_official 등)
	private static final Set<String> RESERVED_PREFIXES = Set.of(
			"admin", "manager", "official", "system", "dobong", "library", "librarian");

	private LoginIds() {
	}

	/** 가입용. 앞뒤 공백 제거, 소문자로 바꾼 뒤 규칙 검사. 맞지 않으면 400 INVALID_LOGIN_ID */
	public static String normalizeAndValidate(String raw) {
		String loginId = normalizeAndValidateFormat(raw);
		if (isReserved(loginId)) {
			throw invalid("사용할 수 없는 아이디입니다.");
		}
		return loginId;
	}

	/**
	 * 형식만 검사 (관리자 계정 추가용, V13)
	 *
	 * 금지 아이디(admin, staff 등)는 참가자가 관리자를 사칭하지 못하게 막는 것이라 관리자에게는 적용하지 않음
	 */
	public static String normalizeAndValidateFormat(String raw) {
		if (raw == null || raw.isBlank()) {
			throw invalid("아이디를 입력해 주세요.");
		}
		String loginId = raw.strip().toLowerCase(Locale.ROOT);
		if (loginId.length() < MIN_LENGTH || loginId.length() > MAX_LENGTH) {
			throw invalid("아이디는 " + MIN_LENGTH + "자 이상 " + MAX_LENGTH + "자 이하로 입력해 주세요.");
		}
		if (!ALLOWED.matcher(loginId).matches()) {
			throw invalid("아이디는 영문, 숫자, 밑줄(_)만 쓸 수 있습니다.");
		}
		char first = loginId.charAt(0);
		if (first < 'a' || first > 'z') {
			throw invalid("아이디는 영문으로 시작해야 합니다.");
		}
		return loginId;
	}

	/** 로그인용. 규칙 검사 없이 조회할 값만 만듦 (규칙을 알려 주면 아이디 존재 여부를 짐작할 수 있어서) */
	public static String normalizeForLookup(String raw) {
		return raw == null ? "" : raw.strip().toLowerCase(Locale.ROOT);
	}

	static boolean isReserved(String loginId) {
		return RESERVED.contains(loginId) || RESERVED_PREFIXES.stream().anyMatch(loginId::startsWith);
	}

	private static ApiException invalid(String message) {
		return ApiException.badRequest("INVALID_LOGIN_ID", message);
	}
}
