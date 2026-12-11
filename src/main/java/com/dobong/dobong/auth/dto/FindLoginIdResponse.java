package com.dobong.dobong.auth.dto;

/**
 * 아이디 찾기 응답
 *
 * @param maskedLoginId 앞 2자만 보이고 나머지는 * (글자 수는 그대로). 예: hong123 → ho*****
 */
public record FindLoginIdResponse(String maskedLoginId) {
}
