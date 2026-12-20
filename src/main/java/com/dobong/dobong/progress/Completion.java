package com.dobong.dobong.progress;

/**
 * 참가자 한 명의 완주 판정 결과 (F-0601). DB에 접근하지 않는 순수 계산이다.
 *
 * 판정 기준은 서평 편수, 대출 권수, 쪽수다 (도서관 답변 2026-12-01).
 * <ul>
 *   <li>셋 다 채움 → 완주 승인 대기</li>
 *   <li>서평 편수와 대출 권수만 채움 (쪽수만 모자람) → 완주 승인 예정자</li>
 *   <li>그 밖 → 진행 중</li>
 * </ul>
 * 대출 권수는 {@link EnrollmentTarget#loanCount()}를 쓴다. 관리자가 확인한 값이 없으면 예상 대출 권수(내 서재에 등록한 책 수)다.
 *
 * @param pages   누적 쪽수 / 코스 완주 쪽수
 * @param reviews 서평 편수 / 코스 서평 편수
 * @param books   판정에 쓰는 대출 권수 / 코스 대출 권수
 */
public record Completion(CompletionStatus status, Goal pages, Goal reviews, Goal books) {

	public static Completion of(EnrollmentTarget target, ReadingProgress progress) {
		Goal pages = new Goal(progress.readPages(), target.targetPages());
		Goal reviews = new Goal(progress.reviewCount(), target.targetReviews());
		Goal books = new Goal(target.loanCount(), target.targetBooks());
		return new Completion(judge(target.completed(), pages, reviews, books), pages, reviews, books);
	}

	/**
	 * 참가자 본인 화면에 보여 줄 상태. 완주 승인 예정자는 참가자에게 보일지 정하지 않아서(도서관 확인 전) 진행 중으로 보낸다.
	 */
	public CompletionStatus statusForParticipant() {
		return status == CompletionStatus.APPROVAL_EXPECTED ? CompletionStatus.IN_PROGRESS : status;
	}

	private static CompletionStatus judge(boolean approvedByLibrarian, Goal pages, Goal reviews, Goal books) {
		if (approvedByLibrarian) {
			return CompletionStatus.COMPLETED;
		}
		if (!reviews.met() || !books.met()) {
			return CompletionStatus.IN_PROGRESS;
		}
		return pages.met() ? CompletionStatus.PENDING_APPROVAL : CompletionStatus.APPROVAL_EXPECTED;
	}
}
