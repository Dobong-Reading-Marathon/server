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
 * 기존 회원 참가 등록 요청 (F-0805). 이미 가입한 사람이 방문 신청했을 때 참가만 등록
 *
 * - 회원은 전화번호 + 이름으로 찾음 (비밀번호 초기화와 같은 방식). 둘 다 맞아야 함
 * - loanMemberNo: 회원에게 대출회원번호가 없을 때만 필요. 이미 있으면 바꾸지 않음
 * - adultConfirmed: 신청서의 생년월일로 관리자가 확인. 회원의 성인 확인 기록이 없으면 등록 시각으로 남김
 * - toString은 개인정보를 가림
 */
public record ExistingMemberEnrollRequest(
		@NotBlank(message = "이름을 입력해 주세요.")
		@Size(max = 50, message = "이름은 50자 이하로 입력해 주세요.")
		String name,

		@NotBlank(message = "전화번호를 입력해 주세요.")
		@Size(max = 20, message = "전화번호 형식이 올바르지 않습니다.")
		String phone,

		@Size(max = LoanMemberNos.MAX_LENGTH, message = LoanMemberNos.SIZE_MESSAGE)
		@Pattern(regexp = LoanMemberNos.PATTERN, message = LoanMemberNos.PATTERN_MESSAGE)
		String loanMemberNo,

		@NotNull(message = "만 19세 이상인지 확인해 주세요.")
		@AssertTrue(message = "만 19세 이상만 등록할 수 있습니다.")
		Boolean adultConfirmed,

		@NotNull(message = "코스를 선택해 주세요.")
		@Positive(message = "코스를 선택해 주세요.")
		Long courseId,

		FamilyRole familyRole,

		@Positive(message = "가족 대표의 참가를 선택해 주세요.")
		Long familyLeaderEnrollmentId) {

	@Override
	public String toString() {
		return "ExistingMemberEnrollRequest[name=***, phone=***, loanMemberNo=***, adultConfirmed=" + adultConfirmed
				+ ", courseId=" + courseId + ", familyRole=" + familyRole
				+ ", familyLeaderEnrollmentId=" + familyLeaderEnrollmentId + "]";
	}
}
