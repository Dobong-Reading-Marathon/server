package com.dobong.dobong.participant;

import com.dobong.dobong.enrollment.FamilyRole;

/**
 * 참가자의 가족 풀코스 정보 (F-0203). 관리자 화면(목록, 상세, 엑셀)이 쓴다. 가족 코스가 아니면 ParticipantRow.family는 null
 *
 * @param role               LEADER(대표, 30권 대출 대상) / MEMBER(구성원)
 * @param leaderEnrollmentId 구성원이 연결된 대표의 참가 id. 대표이거나 대표가 탈퇴했으면 null
 * @param leaderName         구성원이 연결된 대표 이름. 대표이거나 대표가 탈퇴했으면 null
 * @param memberCount        대표에 연결된 구성원 수. 구성원이면 0
 */
public record ParticipantFamily(FamilyRole role, Long leaderEnrollmentId, String leaderName, int memberCount) {

	// 구성원인데 대표가 탈퇴해 연결이 끊긴 경우
	public boolean leaderMissing() {
		return role == FamilyRole.MEMBER && leaderEnrollmentId == null;
	}

	// 엑셀·목록에 쓰는 한 줄 설명
	public String label() {
		if (role == FamilyRole.LEADER) {
			return "대표 (구성원 " + memberCount + "명)";
		}
		return leaderMissing() ? "구성원 (대표 없음)" : "구성원 (대표: " + leaderName + ")";
	}
}
