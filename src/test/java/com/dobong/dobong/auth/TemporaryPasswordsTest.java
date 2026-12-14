package com.dobong.dobong.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class TemporaryPasswordsTest {

	@Test
	@DisplayName("10자, 허용된 글자만, 영문·숫자·특수문자 모두 포함, 비밀번호 규칙 통과 (1000번)")
	void rules() {
		String allowed = TemporaryPasswords.LETTERS + TemporaryPasswords.DIGITS + TemporaryPasswords.SPECIALS;
		for (int i = 0; i < 1000; i++) {
			String pw = TemporaryPasswords.generate();
			assertThat(pw).hasSize(TemporaryPasswords.LENGTH);
			assertThat(pw.chars()).allMatch(c -> allowed.indexOf(c) >= 0);
			assertThat(pw.chars()).anyMatch(c -> TemporaryPasswords.LETTERS.indexOf(c) >= 0);
			assertThat(pw.chars()).anyMatch(c -> TemporaryPasswords.DIGITS.indexOf(c) >= 0);
			assertThat(pw.chars()).anyMatch(c -> TemporaryPasswords.SPECIALS.indexOf(c) >= 0);
			assertThatCode(() -> PasswordPolicy.validate(pw, "01012345678")).doesNotThrowAnyException();
		}
	}

	@Test
	@DisplayName("전화로 불러 줄 때 헷갈리는 글자(0 o 1 l i)는 쓰지 않는다")
	void noConfusingCharacters() {
		for (int i = 0; i < 1000; i++) {
			assertThat(TemporaryPasswords.generate()).doesNotContain("0", "o", "1", "l", "i");
		}
	}

	@Test
	@DisplayName("매번 다른 값 (1000번에 겹침 없음)")
	void random() {
		Set<String> seen = new HashSet<>();
		for (int i = 0; i < 1000; i++) {
			seen.add(TemporaryPasswords.generate());
		}
		assertThat(seen).hasSize(1000);
	}
}
