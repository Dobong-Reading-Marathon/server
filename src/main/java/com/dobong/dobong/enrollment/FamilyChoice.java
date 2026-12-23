package com.dobong.dobong.enrollment;

/**
 * 참가 신청·코스 변경 때 받은 가족 풀코스 선택 (F-0203). 가족 코스가 아니면 쓰지 않음
 *
 * @param role          LEADER(대표로 신청) / MEMBER(구성원으로 신청)
 * @param leaderLoginId 구성원일 때 대표의 아이디
 * @param leaderName    구성원일 때 대표의 이름
 */
public record FamilyChoice(FamilyRole role, String leaderLoginId, String leaderName) {

	// 대표 아이디·이름은 다른 사람의 개인정보라 로그에 남기지 않음
	@Override
	public String toString() {
		return "FamilyChoice[role=" + role + ", leaderLoginId=***, leaderName=***]";
	}
}
