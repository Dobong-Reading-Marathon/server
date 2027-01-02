package com.dobong.dobong.participant;

import java.time.Instant;

/**
 * 관리자가 확인한 누적 쪽수. 관리자 화면에서만 쓰고, 참가자 화면에는 보내지 않는다.
 *
 * @param pages    관리자가 확인한 누적 쪽수
 * @param expected 확인 당시 앱에 기록한 누적 쪽수
 * @param at       확인 시각
 */
public record VerifiedPages(int pages, int expected, Instant at) {

	/** 확인한 쪽수에, 확인 뒤 늘어난 쪽수를 더한다. 0 아래로는 내려가지 않는다 */
	public int apply(int recordedPages) {
		return Math.max(0, pages + recordedPages - expected);
	}
}
