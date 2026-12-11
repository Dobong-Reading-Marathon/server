package com.dobong.dobong.auth;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.dobong.dobong.common.ApiException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PasswordPolicyTest {

	private static final String PHONE = "01012345678";

	@ParameterizedTest
	@ValueSource(strings = {
			"reading1!",   // 영문 + 숫자 + 특수문자
			"read!ng1",    // 딱 8자
			"Marathon1!",  // 대문자는 있어도 되고 없어도 됨
			"책읽기book77~", // 한글이 섞여도 됨
			"a1_b2-c3.d4",
			"hong123!"     // 아이디가 들어가도 됨 (아이디 규칙 없음)
	})
	@DisplayName("규칙에 맞는 비밀번호는 통과한다")
	void accepts(String password) {
		assertThatCode(() -> PasswordPolicy.validate(password, PHONE)).doesNotThrowAnyException();
	}

	@Test
	@DisplayName("딱 64자는 통과한다")
	void accepts64() {
		String password = "a1!" + "b".repeat(61);
		assertThatCode(() -> PasswordPolicy.validate(password, PHONE)).doesNotThrowAnyException();
	}

	@ParameterizedTest
	@ValueSource(strings = {
			"read12!",           // 7자
			"reading2027",       // 특수문자 없음
			"abcdefg!",          // 숫자 없음
			"1234567!",          // 영문 없음
			"책읽기1234가나",     // 한글은 특수문자로 치지 않음
			"abcd 123!",         // 공백
			"pw12345678xx!"      // 전화번호 뒤 8자리 포함
	})
	@DisplayName("규칙에 맞지 않으면 INVALID_PASSWORD")
	void rejects(String password) {
		assertThatThrownBy(() -> PasswordPolicy.validate(password, PHONE))
				.isInstanceOf(ApiException.class)
				.extracting("code").isEqualTo("INVALID_PASSWORD");
	}

	@Test
	@DisplayName("65자는 거부한다")
	void rejects65() {
		String password = "a1!" + "b".repeat(62);
		assertThatThrownBy(() -> PasswordPolicy.validate(password, PHONE)).isInstanceOf(ApiException.class);
	}

	@Test
	@DisplayName("64자 안이어도 UTF-8로 72바이트를 넘으면 거부한다")
	void rejectsOver72Bytes() {
		String password = "a1!" + "가".repeat(24); // 27자, 3 + 72 = 75바이트
		assertThatThrownBy(() -> PasswordPolicy.validate(password, PHONE)).isInstanceOf(ApiException.class);
	}

	@Test
	@DisplayName("null은 거부한다")
	void rejectsNull() {
		assertThatThrownBy(() -> PasswordPolicy.validate(null, PHONE)).isInstanceOf(ApiException.class);
	}
}
