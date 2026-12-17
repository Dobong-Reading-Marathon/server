package com.dobong.dobong.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.dobong.dobong.common.ApiException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class LoginIdsTest {

	@Test
	@DisplayName("앞뒤 공백을 지우고 소문자로 바꾼다")
	void normalizes() {
		assertThat(LoginIds.normalizeAndValidate("  Hong_123 ")).isEqualTo("hong_123");
	}

	@ParameterizedTest
	@ValueSource(strings = {"hong", "hong123", "reader_2027", "a234567890123456789z", "badminton", "testing"})
	@DisplayName("규칙에 맞는 아이디는 통과한다 (4자, 20자, 금지어로 시작하지 않으면 포함은 됨)")
	void accepts(String loginId) {
		assertThat(LoginIds.normalizeAndValidate(loginId)).isEqualTo(loginId);
	}

	@ParameterizedTest
	@ValueSource(strings = {
			"",                       // 빈 값
			"abc",                    // 3자
			"a2345678901234567890z",  // 21자
			"1hong",                  // 숫자로 시작
			"_hong",                  // 밑줄로 시작
			"hong gil",               // 공백
			"hong-123",               // 하이픈
			"홍길동",                  // 한글
			"ｈｏｎｇ123",              // 전각 문자
			"admin", "Admin1", "administrator", "root", "test", "manager01",
			"dobong", "dobong_lib", "library", "librarian", "official_hong", "system"
	})
	@DisplayName("규칙에 맞지 않거나 사칭할 수 있는 아이디는 INVALID_LOGIN_ID")
	void rejects(String loginId) {
		assertThatThrownBy(() -> LoginIds.normalizeAndValidate(loginId))
				.isInstanceOf(ApiException.class)
				.extracting("code").isEqualTo("INVALID_LOGIN_ID");
	}

	@Test
	@DisplayName("null은 거부한다")
	void rejectsNull() {
		assertThatThrownBy(() -> LoginIds.normalizeAndValidate(null)).isInstanceOf(ApiException.class);
	}

	@Test
	@DisplayName("로그인 조회용은 검사 없이 소문자로만 바꾼다")
	void lookup() {
		assertThat(LoginIds.normalizeForLookup(" HONG123 ")).isEqualTo("hong123");
		assertThat(LoginIds.normalizeForLookup("010-1234")).isEqualTo("010-1234");
		assertThat(LoginIds.normalizeForLookup(null)).isEmpty();
	}

	@Test
	@DisplayName("관리자용 형식 검사는 금지어(admin 등)를 막지 않고 형식만 본다 (V13)")
	void formatOnlyForAdmins() {
		assertThat(LoginIds.normalizeAndValidateFormat(" Admin_Kim ")).isEqualTo("admin_kim");
		assertThat(LoginIds.normalizeAndValidateFormat("staff")).isEqualTo("staff");
		assertThatThrownBy(() -> LoginIds.normalizeAndValidateFormat("kim-lib"))
				.isInstanceOf(ApiException.class).extracting("code").isEqualTo("INVALID_LOGIN_ID");
		assertThatThrownBy(() -> LoginIds.normalizeAndValidate("admin_kim"))
				.isInstanceOf(ApiException.class).extracting("code").isEqualTo("INVALID_LOGIN_ID");
	}
}
