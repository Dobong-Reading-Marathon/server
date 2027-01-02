package com.dobong.dobong.participant.dto;

import com.dobong.dobong.participant.Participant;
import com.dobong.dobong.participant.VerifiedPages;
import java.time.Instant;

/**
 * 참가자 한 명의 누적 쪽수. 관리자 화면에서 앱에 기록한 값과 확인한 값을 나란히 보여 준다.
 *
 * 판정에 쓰는 값 = 지금 누적 쪽수 + (확인한 쪽수 - 확인 당시 누적 쪽수).
 *
 * @param expected                앱에 기록한 누적 쪽수
 * @param verifiedPages           관리자가 확인한 누적 쪽수. 확인 전에는 null
 * @param verifiedExpected        확인 당시 앱에 기록한 누적 쪽수. 확인 전에는 null
 * @param verifiedAt              확인 시각. 확인 전에는 null
 * @param pagesAddedSinceVerified 확인 뒤 늘어난 쪽수. 기록을 지웠으면 음수. 확인 전에는 0
 * @param judged                  관리자 화면의 완주 판정에 쓰는 누적 쪽수
 */
public record PagesInfo(
		int expected,
		Integer verifiedPages,
		Integer verifiedExpected,
		Instant verifiedAt,
		int pagesAddedSinceVerified,
		int judged) {

	public static PagesInfo of(Participant participant) {
		int expected = participant.recordedPages();
		int judged = participant.progress().readPages();
		VerifiedPages verified = participant.row().verifiedPages();
		if (verified == null) {
			return new PagesInfo(expected, null, null, null, 0, judged);
		}
		return new PagesInfo(expected, verified.pages(), verified.expected(), verified.at(),
				expected - verified.expected(), judged);
	}
}
