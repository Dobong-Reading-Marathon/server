package com.dobong.dobong.participant;

import com.dobong.dobong.progress.EnrollmentTarget;
import java.time.Instant;

/**
 * 참가자 한 명의 참가 신청과 코스 기준, 회원 정보. 참가자 목록(F-0801)과 사용자별 기록 조회(F-0802)가 쓴다.
 *
 * @param phone         숫자만 (01012345678)
 * @param loanMemberNo  대출회원번호. 없으면 null (사용자별 기록 조회에서만 보냄)
 * @param certificateNo      인증서 번호. 완주 승인(F-0803) 전에는 null
 * @param approvedAt         완주 승인 시각. 승인 전에는 null
 * @param verifiedLoanAt     관리자가 대출 권수를 확인한 시각. 확인한 값은 target에 있다. 확인 전에는 null
 * @param verifiedPages      관리자가 확인한 누적 쪽수. 확인 전에는 null
 * @param approvalNote       완주 승인 사유. 기준을 못 채웠는데 승인했을 때 적음. 없으면 null
 * @param enrolledAt         참가 신청 시각
 * @param family             가족 풀코스 정보 (F-0203). 가족 코스가 아니면 null
 */
public record ParticipantRow(
		EnrollmentTarget target,
		long userId,
		String name,
		String phone,
		String loanMemberNo,
		String certificateNo,
		Instant approvedAt,
		Instant verifiedLoanAt,
		VerifiedPages verifiedPages,
		String approvalNote,
		Instant enrolledAt,
		ParticipantFamily family) {
}
