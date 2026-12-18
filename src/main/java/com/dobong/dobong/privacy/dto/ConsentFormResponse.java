package com.dobong.dobong.privacy.dto;

import java.time.LocalDate;
import java.util.List;

/**
 * 현재 개인정보 수집·이용 동의문 (가입 화면)
 *
 * @param version       회원가입 요청의 consentFormVersion으로 그대로 보냄
 * @param effectiveFrom 이 동의문을 쓰기 시작한 날
 * @param sections      순서대로. body는 일반 텍스트 (HTML로 넣지 말고 글자로 표시)
 */
public record ConsentFormResponse(int version, LocalDate effectiveFrom, List<Section> sections) {

	public record Section(String title, String body) {
	}
}
