package com.dobong.dobong.auth.dto;

import com.dobong.dobong.common.LoanMemberNos;
import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * 회원가입 요청 (F-0101)
 *
 * 여기서는 빈 값, 길이, 글자 종류만 검사. 아이디·전화번호 형식과 비밀번호 규칙은 서비스에서 검사.
 * toString은 개인정보가 로그에 찍히지 않게 가림.
 */
public record SignupRequest(
		// 영문 소문자로 시작, 영문 소문자·숫자·_, 4~20자 (LoginIds). 대문자는 소문자로 바꿔 저장
		@NotBlank(message = "아이디를 입력해 주세요.")
		@Size(max = 50, message = "아이디는 20자 이하로 입력해 주세요.")
		String loginId,

		@NotBlank(message = "이름을 입력해 주세요.")
		@Size(max = 50, message = "이름은 50자 이하로 입력해 주세요.")
		@Pattern(regexp = "^[^\\p{Cntrl}<>]*$", message = "이름에 사용할 수 없는 문자가 있습니다.")
		String name,

		@NotBlank(message = "전화번호를 입력해 주세요.")
		@Size(max = 20, message = "전화번호 형식이 올바르지 않습니다.")
		String phone,

		@NotNull(message = "비밀번호를 입력해 주세요.")
		@Size(max = 100, message = "비밀번호가 너무 깁니다.")
		String password,

		// 필수 (동의문 2번, V23). 동명이인 구분과 통계에 씀
		@NotBlank(message = "대출회원번호를 입력해 주세요.")
		@Size(max = LoanMemberNos.MAX_LENGTH, message = LoanMemberNos.SIZE_MESSAGE)
		@Pattern(regexp = LoanMemberNos.PATTERN, message = LoanMemberNos.PATTERN_MESSAGE)
		String loanMemberNo,

		@NotNull(message = "개인정보 수집·이용에 동의해 주세요.")
		@AssertTrue(message = "개인정보 수집·이용에 동의해야 가입할 수 있습니다.")
		Boolean privacyAgreed,

		// 독서 독려 알림 수신 동의 (선택). 보내지 않으면 동의 안 함으로 본다
		Boolean reminderAgreed,

		// 화면에 보여 준 수집·이용 동의문 버전 (GET /api/consent-form 의 version). 현재 버전과 다르면 409
		// 예전 이름 privacyPolicyVersion도 받음 (프론트가 바꿀 때까지)
		@JsonAlias("privacyPolicyVersion")
		@NotNull(message = "개인정보 수집·이용 동의문 버전이 필요합니다.")
		@Positive(message = "개인정보 수집·이용 동의문 버전이 올바르지 않습니다.")
		Integer consentFormVersion,

		// 예전 선택항목(대출자번호) 동의. V23부터 대출자번호가 필수항목이라 받기만 하고 쓰지 않음 (프론트가 뺄 때까지)
		Boolean optionalAgreed,

		// "만 19세 이상입니다" 확인 (필수, V23)
		@NotNull(message = "만 19세 이상인지 확인해 주세요.")
		@AssertTrue(message = "만 19세 이상만 가입할 수 있습니다.")
		Boolean adultConfirmed) {

	@Override
	public String toString() {
		return "SignupRequest[loginId=***, name=***, phone=***, password=***, loanMemberNo=***, privacyAgreed=" + privacyAgreed
				+ ", reminderAgreed=" + reminderAgreed + ", consentFormVersion=" + consentFormVersion
				+ ", optionalAgreed=" + optionalAgreed + ", adultConfirmed=" + adultConfirmed + "]";
	}
}
