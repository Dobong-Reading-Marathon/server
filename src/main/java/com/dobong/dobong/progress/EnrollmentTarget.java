package com.dobong.dobong.progress;

/**
 * 참가 신청 하나와 그 코스의 완주 기준. 완주 판정에 쓴다.
 *
 * @param completed            사서가 완주를 승인했으면 true (enrollments.status = 'COMPLETED')
 * @param registeredBooks      내 서재에 등록한 책 수. 예상 대출 권수
 * @param verifiedLoanCount    관리자가 확인한 대출 권수 (F-0803). 확인 전에는 null
 * @param verifiedLoanExpected 관리자가 확인한 때의 예상 대출 권수. 확인 전, 또는 V18 전에 승인했으면 null
 */
public record EnrollmentTarget(
		long enrollmentId,
		long roundId,
		int year,
		int roundNo,
		long courseId,
		String courseName,
		boolean family,
		int targetPages,
		int targetBooks,
		int targetReviews,
		boolean completed,
		int registeredBooks,
		Integer verifiedLoanCount,
		Integer verifiedLoanExpected) {

	/**
	 * 완주 판정에 쓰는 대출 권수.
	 *
	 * <ul>
	 *   <li>관리자가 확인하지 않았으면 예상 대출 권수</li>
	 *   <li>확인했으면 확인값에, 확인 뒤 새로 등록한 책 수를 더한다. 0 아래로는 내려가지 않는다</li>
	 *   <li>확인 당시 예상 값을 모르면(V18 전 승인) 확인값 그대로</li>
	 * </ul>
	 */
	public int loanCount() {
		if (verifiedLoanCount == null) {
			return registeredBooks;
		}
		if (verifiedLoanExpected == null) {
			return verifiedLoanCount;
		}
		return Math.max(0, verifiedLoanCount + booksAddedSinceVerified());
	}

	/** 확인 뒤 새로 등록한 책 수. 책을 지웠으면 음수. 확인 당시 예상 값을 모르면 0 */
	public int booksAddedSinceVerified() {
		if (verifiedLoanCount == null || verifiedLoanExpected == null) {
			return 0;
		}
		return registeredBooks - verifiedLoanExpected;
	}
}
