package com.dobong.dobong.enrollment.dto;

import com.dobong.dobong.enrollment.FamilyChoice;
import com.dobong.dobong.enrollment.FamilyRole;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * 코스 변경 요청 (F-0202). 같은 회차의 코스만
 *
 * 가족 풀코스로 바꾸거나 가족 풀코스 안에서 역할·대표를 바꿀 때는 가족 칸을 같이 보냄 (F-0203). 규칙은 참가 신청과 같음
 */
public record CourseChangeRequest(
		@NotNull(message = "코스를 선택해 주세요.")
		@Positive(message = "코스를 선택해 주세요.")
		Long courseId,

		// LEADER(대표) / MEMBER(구성원)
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
		return "CourseChangeRequest[courseId=" + courseId + ", familyRole=" + familyRole
				+ ", familyLeaderLoginId=***, familyLeaderName=***]";
	}
}
