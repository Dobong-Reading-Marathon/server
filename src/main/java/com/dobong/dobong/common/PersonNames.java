package com.dobong.dobong.common;

import java.text.Normalizer;

/**
 * 이름 비교 (아이디 찾기, 관리자 비밀번호 초기화)
 *
 * - 앞뒤 공백 무시
 * - 한글은 기기마다 조합 방식(NFC/NFD)이 다를 수 있어 같은 형태로 맞춰 비교
 * - 그 외에는 정확히 같아야 함 (띄어쓰기, 오타는 다른 이름)
 */
public final class PersonNames {

	private PersonNames() {
	}

	public static boolean same(String saved, String input) {
		if (saved == null || input == null) {
			return false;
		}
		return normalize(saved).equals(normalize(input));
	}

	private static String normalize(String name) {
		return Normalizer.normalize(name.strip(), Normalizer.Form.NFC);
	}
}
