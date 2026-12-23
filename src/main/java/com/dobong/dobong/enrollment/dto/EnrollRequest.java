package com.dobong.dobong.enrollment.dto;

import com.dobong.dobong.enrollment.FamilyChoice;
import com.dobong.dobong.enrollment.FamilyRole;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * 참가 신청 요청
 *
 * 회원은 로그인 토큰으로 정함. 본문으로 회원 id를 받지 않음.
 * 회차는 코스에서 정해지므로 코스 id만 받음.
 * 가족 풀코스면 familyRole 필수, 구성원이면 대표 아이디·이름 필수 (F-0203). 다른 코스면 가족 칸은 무시
 */
public record EnrollRequest(
		@NotNull(message = "코스를 선택해 주세요.")
		@Positive(message = "코스를 선택해 주세요.")
		Long courseId,

		// LEADER(대표로 신청) / MEMBER(구성원으로 신청)
		FamilyRole familyRole,

		@Size(max = 50, message = "대표자 아이디가 너무 깁니다.")
		String familyLeaderLoginId,

		@Size(max = 50, message = "대표자 이름은 50자 이하로 입력해 주세요.")
		@Pattern(regexp = "^[^\\p{Cntrl}<>]*$", message = "대표자 이름에 사용할 수 없는 문자가 있습니다.")
		String familyLeaderName) {

	public FamilyChoice family() {
		return new FamilyChoice(familyRole, familyLeaderLoginId, familyLeaderName);
	}

	@Override
	public String toString() {
		return "EnrollRequest[courseId=" + courseId + ", familyRole=" + familyRole
				+ ", familyLeaderLoginId=***, familyLeaderName=***]";
	}
}
