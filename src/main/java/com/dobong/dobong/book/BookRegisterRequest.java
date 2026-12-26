package com.dobong.dobong.book;


import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/**
 * 도서 수동 등록 요청 (F-0301).
 * 프론트가 보낸 값을 받는 상자이고, 빈 값이나 잘못된 형식은 여기서 걸러진다.
 * 도서관 등록번호는 필수이며, 등록번호가 있으면 도서관 소장 도서로 저장한다.
 * 등록번호 입력 방식은 선택값이며, 보내지 않으면 null로 저장한다.
 * 아동도서 여부(F-0303)는 선택값이며, 보내지 않으면 false로 처리한다.
 */

public record BookRegisterRequest(
        // 어느 참가 신청에 등록할지
        @NotNull Long enrollmentId,

        // 필수: 도서명, 저자, 전체 쪽수(1 이상)
        @NotBlank String title,
        @NotBlank String author,
        @NotNull @Positive Integer totalPages,

        // 선택: ISBN은 값이 있을 때만 하이픈 없는 13자리 숫자인지 검사한다.
        @Pattern(regexp = "^\\d{13}$", message = "ISBN은 하이픈 없이 13자리 숫자입니다.") String isbn,
        String publisher,
        Integer publishYear,

        // 내서재 정보(enrollment_books)
        // 필수: 도서관 등록번호. 앞뒤 공백을 지운 뒤 30자 이내.
        @NotBlank(message = "도서 등록번호를 입력해 주세요.")
        @Size(max = 30, message = "도서 등록번호는 30자 이하로 입력해 주세요.")
        String registrationNo,
        LocalDate loanDate,
        LocalDate returnDate,

        // 아동도서 여부, 보내지 않으면 false
        Boolean children,

        // 선택: 표지 주소(예스24 검색 결과). 값이 있으면 https://로 시작하고 500자 이내
        @Size(max = Book.COVER_URL_MAX_LENGTH, message = "표지 주소는 " + Book.COVER_URL_MAX_LENGTH + "자 이내입니다.")
        @Pattern(regexp = "^$|^https://.*", flags = Pattern.Flag.CASE_INSENSITIVE, message = "표지 주소는 https://로 시작해야 합니다.") String coverUrl,

        // 선택: 등록번호 입력 방식 (PHOTO: 촬영, MANUAL: 직접 입력). 보내지 않으면 null
        RegistrationInputType registrationInputType
) {
    // 등록번호 앞뒤 공백을 지운다. 검증(@NotBlank, @Size)은 지운 뒤의 값으로 된다.
    public BookRegisterRequest {
        if (registrationNo != null) {
            registrationNo = registrationNo.strip();
        }
    }
}