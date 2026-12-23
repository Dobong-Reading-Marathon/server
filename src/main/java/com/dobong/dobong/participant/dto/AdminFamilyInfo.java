package com.dobong.dobong.participant.dto;

import com.dobong.dobong.enrollment.FamilyRole;
import com.dobong.dobong.participant.ParticipantFamily;
import com.dobong.dobong.participant.ParticipantRepository.FamilyMemberRow;
import java.util.List;

/**
 * 관리자 화면의 가족 풀코스 정보 (F-0203). 가족 코스가 아니면 응답의 family는 null
 *
 * @param role               LEADER(대표, 30권 대출 대상) / MEMBER(구성원)
 * @param leaderEnrollmentId 구성원이 연결된 대표의 참가 id. 대표이거나 대표가 탈퇴했으면 null
 * @param leaderName         구성원이 연결된 대표 이름. 대표이거나 대표가 탈퇴했으면 null
 * @param memberCount        대표에 연결된 구성원 수. 구성원이면 0
 * @param leaderMissing      구성원인데 대표가 탈퇴해 연결이 끊겼으면 true
 * @param members            대표의 구성원 (참가 id, 이름). 상세에서 대표일 때만, 목록과 구성원은 null
 */
public record AdminFamilyInfo(FamilyRole role, Long leaderEnrollmentId, String leaderName, int memberCount,
		boolean leaderMissing, List<Member> members) {

	public record Member(long enrollmentId, String name) {
	}

	public static AdminFamilyInfo of(ParticipantFamily f, List<FamilyMemberRow> members) {
		if (f == null) {
			return null;
		}
		List<Member> list = members == null ? null
				: members.stream().map(m -> new Member(m.enrollmentId(), m.name())).toList();
		return new AdminFamilyInfo(f.role(), f.leaderEnrollmentId(), f.leaderName(), f.memberCount(),
				f.leaderMissing(), list);
	}
}
