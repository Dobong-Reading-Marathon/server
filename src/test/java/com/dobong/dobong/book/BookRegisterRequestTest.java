package com.dobong.dobong.book;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class BookRegisterRequestTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    /** 등록번호와 표지 주소만 바꿔 가며 쓰는 요청. 나머지는 정상값 (입력 방식은 보내지 않음) */
    private BookRegisterRequest request(String registrationNo, String coverUrl) {
        return new BookRegisterRequest(1L, "어린왕자", "생텍쥐페리", 100,
                null, null, null, registrationNo, null, null, null, coverUrl, null);
    }

    private boolean coverUrlInvalid(String coverUrl) {
        return validator.validateProperty(request("EM0000001", coverUrl), "coverUrl").size() > 0;
    }

    private boolean registrationNoInvalid(String registrationNo) {
        return validator.validateProperty(request(registrationNo, null), "registrationNo").size() > 0;
    }

    // ---- 표지 주소 ----

    @Test
    @DisplayName("https:// 는 대소문자 구분 없이 허용한다")
    void allowsHttpsCaseInsensitive() {
        assertThat(coverUrlInvalid("https://image.yes24.com/a.jpg")).isFalse();
        assertThat(coverUrlInvalid("HTTPS://image.yes24.com/a.jpg")).isFalse();
    }

    @Test
    @DisplayName("null과 빈 문자열은 허용한다")
    void allowsNullAndEmpty() {
        assertThat(coverUrlInvalid(null)).isFalse();
        assertThat(coverUrlInvalid("")).isFalse();
    }

    @Test
    @DisplayName("http:// 와 공백만 있는 값은 거부한다")
    void rejectsHttpAndBlank() {
        assertThat(coverUrlInvalid("http://image.yes24.com/a.jpg")).isTrue();
        assertThat(coverUrlInvalid("   ")).isTrue();
    }

    @Test
    @DisplayName("최대 길이를 넘으면 거부한다")
    void rejectsTooLong() {
        String ok = "https://" + "a".repeat(Book.COVER_URL_MAX_LENGTH - 8);
        assertThat(coverUrlInvalid(ok)).isFalse();
        assertThat(coverUrlInvalid(ok + "a")).isTrue();
    }

    // ---- 도서 등록번호 ----

    @Test
    @DisplayName("등록번호가 없으면 거부한다")
    void rejectsNullRegistrationNo() {
        assertThat(registrationNoInvalid(null)).isTrue();
    }

    @Test
    @DisplayName("등록번호가 빈 값이거나 공백만 있으면 거부한다")
    void rejectsBlankRegistrationNo() {
        assertThat(registrationNoInvalid("")).isTrue();
        assertThat(registrationNoInvalid("   ")).isTrue();
    }

    @Test
    @DisplayName("등록번호는 30자까지 허용하고 31자는 거부한다")
    void rejectsTooLongRegistrationNo() {
        assertThat(registrationNoInvalid("A".repeat(30))).isFalse();
        assertThat(registrationNoInvalid("A".repeat(31))).isTrue();
    }

    @Test
    @DisplayName("등록번호 앞뒤 공백은 지우고, 지운 뒤 길이로 검사한다")
    void trimsRegistrationNo() {
        BookRegisterRequest trimmed = request("  " + "A".repeat(30) + "  ", null);

        assertThat(trimmed.registrationNo()).isEqualTo("A".repeat(30));
        assertThat(validator.validateProperty(trimmed, "registrationNo")).isEmpty();
    }

    // ---- 등록번호 입력 방식 ----

    @Test
    @DisplayName("등록번호 입력 방식은 보내지 않아도 허용한다")
    void allowsNullRegistrationInputType() {
        BookRegisterRequest withoutInputType = request("EM0000001", null);

        assertThat(withoutInputType.registrationInputType()).isNull();
        assertThat(validator.validate(withoutInputType)).isEmpty();
    }
}