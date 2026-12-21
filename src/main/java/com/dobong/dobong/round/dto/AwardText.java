package com.dobong.dobong.round.dto;

/**
 * 시상 안내 글 규칙 (F-0204)
 * - 화면에 글 그대로 보여 줌 (HTML 아님). < > 와 줄바꿈 외 제어문자는 받지 않음
 * - 줄바꿈은 \n 으로 통일, 앞뒤 공백 제거, 비어 있으면 null
 */
public final class AwardText {

	// 줄바꿈(\n, \r)과 탭만 허용하는 제어문자 제외 + < > 제외
	public static final String ALLOWED = "^[^<>\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F\\x7F]*$";

	private AwardText() {
	}

	public static String normalize(String text) {
		if (text == null) {
			return null;
		}
		String s = text.replace("\r\n", "\n").replace('\r', '\n').strip();
		return s.isEmpty() ? null : s;
	}
}
