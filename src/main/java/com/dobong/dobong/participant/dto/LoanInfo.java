package com.dobong.dobong.participant.dto;

import com.dobong.dobong.progress.EnrollmentTarget;
import java.time.Instant;

/**
 * 참가자 한 명의 대출 권수 (F-0601, F-0803). 관리자 화면에서 예상 값과 확인한 값을 나란히 보여 준다.
 *
 * 판정에 쓰는 값 = 지금 예상 대출 권수 + (확인한 대출 권수 - 확인 당시 예상 대출 권수).
 * 확인 뒤 참가자가 책을 더 등록하면 그만큼 올라간다. 승인할 때는 이 값으로 바로 확정하지 않고, 사서가 다시 확인한다.
 *
 * @param expected                내 서재에 등록한 책 수. 예상 대출 권수
 * @param verifiedCount           관리자가 확인한 대출 권수. 확인 전에는 null
 * @param verifiedExpected        확인 당시 예상 대출 권수. 확인 전, 또는 확인 당시 값을 모르면(V19 전 승인) null
 * @param verifiedAt              확인 시각. 확인 전에는 null
 * @param booksAddedSinceVerified 확인 뒤 새로 등록한 책 수. 책을 지웠으면 음수. 확인 전에는 0
 * @param judged                  완주 판정에 쓰는 대출 권수
 */
public record LoanInfo(
		int expected,
		Integer verifiedCount,
		Integer verifiedExpected,
		Instant verifiedAt,
		int booksAddedSinceVerified,
		int judged) {

	public static LoanInfo of(EnrollmentTarget target, Instant verifiedAt) {
		return new LoanInfo(target.registeredBooks(), target.verifiedLoanCount(), target.verifiedLoanExpected(),
				verifiedAt, target.booksAddedSinceVerified(), target.loanCount());
	}
}
