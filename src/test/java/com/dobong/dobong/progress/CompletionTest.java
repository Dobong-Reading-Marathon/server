package com.dobong.dobong.progress;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class CompletionTest {

	/** 하프코스: 17,500쪽, 대출 50권, 서평 10편. 관리자 확인 전 */
	private static EnrollmentTarget half(boolean completed, int registeredBooks) {
		return verified(completed, registeredBooks, null, null);
	}

	private static EnrollmentTarget verified(boolean completed, int registeredBooks, Integer verifiedCount,
			Integer verifiedExpected) {
		return new EnrollmentTarget(1, 1, 2027, 1, 3, "하프코스", false, 17500, 50, 10, completed, registeredBooks,
				verifiedCount, verifiedExpected);
	}

	private static ReadingProgress progress(int readPages, int reviewCount) {
		return new ReadingProgress(1, readPages, 0, reviewCount);
	}

	@Test
	@DisplayName("서평, 대출 권수, 쪽수를 모두 채우면 완주 승인 대기")
	void pendingWhenAllMet() {
		Completion completion = Completion.of(half(false, 50), progress(17500, 10));

		assertThat(completion.status()).isEqualTo(CompletionStatus.PENDING_APPROVAL);
	}

	@Test
	@DisplayName("서평과 대출 권수만 채우고 쪽수가 모자라면 완주 승인 예정자")
	void expectedWhenOnlyPagesShort() {
		Completion completion = Completion.of(half(false, 50), progress(17499, 10));

		assertThat(completion.status()).isEqualTo(CompletionStatus.APPROVAL_EXPECTED);
	}

	@Test
	@DisplayName("서평이나 대출 권수가 모자라면 쪽수를 채워도 진행 중")
	void inProgressWhenReviewsOrBooksShort() {
		assertThat(Completion.of(half(false, 50), progress(17500, 9)).status()).isEqualTo(CompletionStatus.IN_PROGRESS);
		assertThat(Completion.of(half(false, 49), progress(17500, 10)).status()).isEqualTo(CompletionStatus.IN_PROGRESS);
		assertThat(Completion.of(half(false, 49), progress(100, 10)).status()).isEqualTo(CompletionStatus.IN_PROGRESS);
	}

	@Test
	@DisplayName("관리자가 확인했으면 확인값에 확인 뒤 새로 등록한 책 수를 더해 판정한다")
	void verifiedPlusAddedBooks() {
		// 확인 당시 40권 등록, 확인값 45권. 그 뒤 5권 더 등록 → 45 + 5 = 50
		EnrollmentTarget target = verified(false, 45, 45, 40);
		assertThat(target.loanCount()).isEqualTo(50);
		assertThat(target.booksAddedSinceVerified()).isEqualTo(5);
		assertThat(Completion.of(target, progress(17500, 10)).status()).isEqualTo(CompletionStatus.PENDING_APPROVAL);

		// 확인값이 예상보다 적은 경우: 40권 등록, 확인 30권, 그 뒤 2권 더 → 32
		assertThat(verified(false, 42, 30, 40).loanCount()).isEqualTo(32);
	}

	@Test
	@DisplayName("판정 대출 권수는 0 아래로 내려가지 않고, 확인 당시 값을 모르면 확인값 그대로")
	void loanCountEdges() {
		assertThat(verified(false, 0, 1, 10).loanCount()).isZero();
		assertThat(verified(true, 30, 52, null).loanCount()).isEqualTo(52);
		assertThat(verified(true, 30, 52, null).booksAddedSinceVerified()).isZero();
	}

	@Test
	@DisplayName("사서가 완주를 승인했으면 기준과 상관없이 완주")
	void completedWhenApproved() {
		Completion completion = Completion.of(half(true, 0), progress(100, 0));

		assertThat(completion.status()).isEqualTo(CompletionStatus.COMPLETED);
	}

	@Test
	@DisplayName("참가자 화면에는 완주 승인 예정자를 진행 중으로 보낸다")
	void statusForParticipant() {
		assertThat(Completion.of(half(false, 50), progress(100, 10)).statusForParticipant())
				.isEqualTo(CompletionStatus.IN_PROGRESS);
		assertThat(Completion.of(half(false, 50), progress(17500, 10)).statusForParticipant())
				.isEqualTo(CompletionStatus.PENDING_APPROVAL);
	}

	@Test
	@DisplayName("쪽수, 서평, 권수에 집계 값과 코스 기준이 들어간다")
	void goals() {
		Completion completion = Completion.of(half(false, 18), progress(12450, 7));

		assertThat(completion.pages()).isEqualTo(new Goal(12450, 17500));
		assertThat(completion.reviews()).isEqualTo(new Goal(7, 10));
		assertThat(completion.books()).isEqualTo(new Goal(18, 50));
	}
}
