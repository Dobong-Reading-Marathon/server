package com.dobong.dobong.auth;

import java.security.SecureRandom;

/**
 * 임시 비밀번호 만들기 (F-0105, 관리자 초기화)
 *
 * - 10자: 영문 소문자·숫자 9자 + 특수문자 1자 (위치는 무작위)
 * - 전화로 불러 주기 쉽게 헷갈리는 글자(0 o, 1 l i)는 빼고, 특수문자도 ! @ # 세 개만 씀
 * - 영문·숫자·특수문자를 모두 넣어 PasswordPolicy를 항상 통과 (서비스에서 한 번 더 검사)
 * - SecureRandom 사용 (예측할 수 없게)
 */
public final class TemporaryPasswords {

	static final int LENGTH = 10;
	static final String LETTERS = "abcdefghjkmnpqrstuvwxyz";
	static final String DIGITS = "23456789";
	static final String SPECIALS = "!@#";
	private static final String LETTERS_AND_DIGITS = LETTERS + DIGITS;

	private static final SecureRandom RANDOM = new SecureRandom();

	private TemporaryPasswords() {
	}

	public static String generate() {
		char[] chars = new char[LENGTH];
		for (int i = 0; i < LENGTH; i++) {
			chars[i] = pick(LETTERS_AND_DIGITS);
		}
		// 영문, 숫자, 특수문자가 꼭 하나씩 들어가게 서로 다른 자리에 넣음
		int letterAt = RANDOM.nextInt(LENGTH);
		int digitAt = otherIndex(letterAt);
		int specialAt = otherIndex(letterAt, digitAt);
		chars[letterAt] = pick(LETTERS);
		chars[digitAt] = pick(DIGITS);
		chars[specialAt] = pick(SPECIALS);
		return new String(chars);
	}

	private static char pick(String from) {
		return from.charAt(RANDOM.nextInt(from.length()));
	}

	private static int otherIndex(int... used) {
		while (true) {
			int candidate = RANDOM.nextInt(LENGTH);
			boolean taken = false;
			for (int u : used) {
				taken |= u == candidate;
			}
			if (!taken) {
				return candidate;
			}
		}
	}
}
