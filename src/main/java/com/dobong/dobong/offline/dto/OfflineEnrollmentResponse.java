package com.dobong.dobong.offline.dto;

import com.dobong.dobong.enrollment.FamilyRole;
import java.time.Instant;

/**
 * 오프라인 접수자 등록·기존 회원 참가 등록 응답 (F-0805)
 *
 * 임시 비밀번호는 새 회원 등록 응답에서만, 이 응답에서 한 번만 볼 수 있음 (DB에는 해시만). 관리자 화면은 보여 주기만 하고 저장하지 않음
 *
 * @param userId                     users.id
 * @param loginId                    로그인 아이디 (참가자에게 안내)
 * @param name                       이름 (맞는 사람인지 다시 확인용)
 * @param enrollmentId               참가 id
 * @param roundId                    회차 id
 * @param courseId                   코스 id
 * @param courseName                 코스 이름
 * @param familyRole                 가족 풀코스 역할. 가족 코스가 아니면 null
 * @param familyLeaderEnrollmentId   구성원이 연결된 대표의 참가 id. 대표·가족 코스 아님이면 null
 * @param temporaryPassword          임시 비밀번호. 기존 회원 참가 등록이면 null
 * @param temporaryPasswordExpiresAt 임시 비밀번호 만료 시각. 기존 회원 참가 등록이면 null
 */
public record OfflineEnrollmentResponse(Long userId, String loginId, String name, Long enrollmentId, Long roundId,
		Long courseId, String courseName, FamilyRole familyRole, Long familyLeaderEnrollmentId,
		String temporaryPassword, Instant temporaryPasswordExpiresAt) {

	@Override
	public String toString() {
		return "OfflineEnrollmentResponse[userId=" + userId + ", loginId=***, name=***, enrollmentId=" + enrollmentId
				+ ", roundId=" + roundId + ", courseId=" + courseId + ", familyRole=" + familyRole
				+ ", temporaryPassword=***]";
	}
}
