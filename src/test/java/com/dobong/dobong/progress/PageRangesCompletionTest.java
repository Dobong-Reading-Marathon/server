package com.dobong.dobong.progress;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PageRangesCompletionTest {

	@Test
	@DisplayName("전체 쪽수의 90% 이상 읽으면 완독이다")
	void completedWhenNinetyPercentOrMore() {
		assertThat(PageRanges.isCompleted(90, 100)).isTrue();
		assertThat(PageRanges.isCompleted(100, 100)).isTrue();
		assertThat(PageRanges.isCompleted(224, 248)).isTrue();
	}

	@Test
	@DisplayName("90%보다 적게 읽으면 완독이 아니다")
	void notCompletedWhenLessThanNinetyPercent() {
		assertThat(PageRanges.isCompleted(89, 100)).isFalse();
		assertThat(PageRanges.isCompleted(223, 248)).isFalse();
		assertThat(PageRanges.isCompleted(0, 100)).isFalse();
	}
}