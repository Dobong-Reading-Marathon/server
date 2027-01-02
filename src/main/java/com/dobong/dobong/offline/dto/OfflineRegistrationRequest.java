package com.dobong.dobong.offline.dto;

import com.dobong.dobong.common.LoanMemberNos;
import com.dobong.dobong.enrollment.FamilyRole;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * 오프라인 접수자 등록 요청 (F-0805). 관리자가 방문 신청서를 보고 입력
 *
 * - loginId를 비우면 서버가 만듦. 넣으면 가입과 같은 아이디 규칙
 * - temporaryPassword를 비우면 서버가 무작위로 만듦. 넣으면 가입과 같은 비밀번호 규칙
 * - writtenConsentConfirmed, adultConfirmed: 신청서의 서면 동의와 생년월일(만 19세 이상)을 관리자가 확인했다는 체크. 생년월일은 받지 않음
 * - 가족 풀코스면 familyRole 필수, 구성원이면 대표의 참가 id 필수
 * - toString은 개인정보·임시 비밀번호를 가림
 */
public record OfflineRegistrationRequest(
		@Size(max = 50, message = "아이디는 20자 이하로 입력해 주세요.")
		String loginId,

		@NotBlank(message = "이름을 입력해 주세요.")
		@Size(max = 50, message = "이름은 50자 이하로 입력해 주세요.")
		@Pattern(regexp = "^[^\\p{Cntrl}<>]*$", message = "이름에 사용할 수 없는 문자가 있습니다.")
		String name,

		@NotBlank(message = "전화번호를 입력해 주세요.")
		@Size(max = 20, message = "전화번호 형식이 올바르지 않습니다.")
		String phone,

		@NotBlank(message = "대출회원번호를 입력해 주세요.")
		@Size(max = LoanMemberNos.MAX_LENGTH, message = LoanMemberNos.SIZE_MESSAGE)
		@Pattern(regexp = LoanMemberNos.PATTERN, message = LoanMemberNos.PATTERN_MESSAGE)
		String loanMemberNo,

		@Size(max = 64, message = "비밀번호는 64자 이하로 입력해 주세요.")
		String temporaryPassword,

		@NotNull(message = "신청서의 개인정보 수집·이용 서면 동의를 확인해 주세요.")
		@AssertTrue(message = "서면 동의를 받은 신청서만 등록할 수 있습니다.")
		Boolean writtenConsentConfirmed,

		@NotNull(message = "만 19세 이상인지 확인해 주세요.")
		@AssertTrue(message = "만 19세 이상만 등록할 수 있습니다.")
		Boolean adultConfirmed,

		@NotNull(message = "코스를 선택해 주세요.")
		@Positive(message = "코스를 선택해 주세요.")
		Long courseId,

		// 가족 풀코스일 때만. LEADER(대표) / MEMBER(구성원)
		FamilyRole familyRole,

		// 구성원일 때 대표의 참가 id (관리자 참가자 목록의 enrollmentId)
		@Positive(message = "가족 대표의 참가를 선택해 주세요.")
		Long familyLeaderEnrollmentId) {

	@Override
	public String toString() {
		return "OfflineRegistrationRequest[loginId=***, name=***, phone=***, loanMemberNo=***, temporaryPassword=***"
				+ ", writtenConsentConfirmed=" + writtenConsentConfirmed + ", adultConfirmed=" + adultConfirmed
				+ ", courseId=" + courseId + ", familyRole=" + familyRole
				+ ", familyLeaderEnrollmentId=" + familyLeaderEnrollmentId + "]";
	}
}
