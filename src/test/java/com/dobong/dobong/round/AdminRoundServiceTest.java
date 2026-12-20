package com.dobong.dobong.round;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.dobong.dobong.common.ApiException;
import com.dobong.dobong.round.dto.AdminRoundItem;
import com.dobong.dobong.round.dto.CourseCreateRequest;
import com.dobong.dobong.round.dto.RoundCreateRequest;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class AdminRoundServiceTest {

	private final RoundRepository roundRepository = mock(RoundRepository.class);
	private final CourseRepository courseRepository = mock(CourseRepository.class);
	private final RoundService roundService = mock(RoundService.class);
	private final AdminRoundService service = new AdminRoundService(roundRepository, courseRepository, roundService);

	private static final List<CourseCreateRequest> COURSES = List.of(
			new CourseCreateRequest("풀코스", false, 0, 140, 30),
			new CourseCreateRequest("하프코스", false, 0, 70, 20));

	private static RoundCreateRequest req(String start, String end, String applyStart, String applyEnd,
			List<CourseCreateRequest> courses) {
		return new RoundCreateRequest(2028, LocalDate.parse(start), LocalDate.parse(end), LocalDate.parse(applyStart),
				LocalDate.parse(applyEnd), courses);
	}

	private static Round round(long id, int year) {
		Round r = Round.create(year, 1, LocalDate.of(year, 1, 4), LocalDate.of(year, 11, 30), null, null);
		ReflectionTestUtils.setField(r, "id", id);
		return r;
	}

	@Test
	@DisplayName("목록: 현재 회차에만 current=true")
	void listMarksCurrent() {
		Round now = round(2L, 2027);
		Round old = round(1L, 2026);
		when(roundRepository.findAllByOrderByYearDescRoundNoDesc()).thenReturn(List.of(now, old));
		when(roundService.findCurrentRound()).thenReturn(Optional.of(now));

		List<AdminRoundItem> items = service.list();
		assertThat(items).extracting(AdminRoundItem::current).containsExactly(true, false);
		assertThat(items).extracting(AdminRoundItem::year).containsExactly(2027, 2026);
	}

	@Test
	@DisplayName("운영 시작이 종료보다 늦으면 INVALID_DATES, 저장하지 않음")
	void periodReversed() {
		assertThatThrownBy(() -> service.create(1L, req("2028-11-30", "2028-01-03", "2028-03-02", "2028-06-30", COURSES)))
				.isInstanceOf(ApiException.class).hasMessageContaining("운영 시작일");
		verify(roundRepository, never()).saveAndFlush(any());
	}

	@Test
	@DisplayName("신청 시작이 마감보다 늦거나, 신청 마감이 운영 종료보다 늦으면 INVALID_DATES")
	void applyDates() {
		assertThatThrownBy(() -> service.create(1L, req("2028-01-03", "2028-11-30", "2028-06-30", "2028-03-02", COURSES)))
				.hasMessageContaining("신청 시작일");
		assertThatThrownBy(() -> service.create(1L, req("2028-01-03", "2028-11-30", "2028-03-02", "2028-12-01", COURSES)))
				.hasMessageContaining("운영 종료일");
		verify(roundRepository, never()).saveAndFlush(any());
	}

	@Test
	@DisplayName("같은 연도가 있으면 409, 저장하지 않음")
	void duplicateYear() {
		when(roundRepository.existsByYear(2028)).thenReturn(true);
		assertThatThrownBy(() -> service.create(1L, req("2028-01-03", "2028-11-30", "2028-03-02", "2028-06-30", COURSES)))
				.isInstanceOf(ApiException.class).hasMessageContaining("같은 연도");
		verify(roundRepository, never()).saveAndFlush(any());
	}

	@Test
	@DisplayName("공백을 지우고 같은 코스 이름이 두 번이면 400, 저장하지 않음")
	void duplicateCourseName() {
		List<CourseCreateRequest> dup = List.of(new CourseCreateRequest("풀코스", false, 0, 140, 30),
				new CourseCreateRequest(" 풀코스 ", false, 0, 70, 20));
		assertThatThrownBy(() -> service.create(1L, req("2028-01-03", "2028-11-30", "2028-03-02", "2028-06-30", dup)))
				.isInstanceOf(ApiException.class).hasMessageContaining("같은 이름의 코스");
		verify(roundRepository, never()).saveAndFlush(any());
	}
}
