package com.dobong.dobong.participant;

import com.dobong.dobong.progress.Completion;
import com.dobong.dobong.progress.ReadingProgress;

/**
 * 참가자 한 명의 회원 정보, 누적 집계(F-0502), 완주 판정(F-0601). 참가자 목록과 명단 다운로드가 같이 쓴다.
 * 관리자 화면 전용이다. 관리자가 확인한 쪽수가 있으면 집계와 판정에 반영한다.
 *
 * @param progress      누적 집계. 쪽수는 확인한 쪽수를 반영한 값
 * @param recordedPages 앱에 기록한 누적 쪽수. 확인한 쪽수를 반영하지 않은 값
 */
public record Participant(ParticipantRow row, ReadingProgress progress, int recordedPages, Completion completion) {

	/**
	 * @param recorded 앱 기록으로 계산한 집계
	 */
	public static Participant of(ParticipantRow row, ReadingProgress recorded) {
		ReadingProgress progress = row.verifiedPages() == null ? recorded
				: new ReadingProgress(recorded.enrollmentId(), row.verifiedPages().apply(recorded.readPages()),
						recorded.completedBooks(), recorded.reviewCount());
		return new Participant(row, progress, recorded.readPages(), Completion.of(row.target(), progress));
	}
}
