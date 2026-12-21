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
import com.dobong.dobong.round.dto.CourseUpdateRequest;
import com.dobong.dobong.round.dto.RoundUpdateRequest;
import com.dobong.dobong.round.dto.RoundCreateRequest;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class AdminRoundServiceTest {

	private final RoundRepository roundRepository = mock(RoundRepository.class);
	private final CourseRepository courseRepository = mock(CourseRepository.class);
	private final RoundService roundService = mock(RoundService.class);
	// 오늘 = 2027-03-10 (한국)
	private final AdminRoundService service = new AdminRoundService(roundRepository, courseRepository, roundService,
			Clock.fixed(Instant.parse("2027-03-10T00:00:00Z"), ZoneId.of("Asia/Seoul")));

	private static final List<CourseCreateRequest> COURSES = List.of(
			new CourseCreateRequest("풀코스", false, 0, 140, 30),
			new CourseCreateRequest("하프코스", false, 0, 70, 20));

	private static RoundCreateRequest req(String start, String end, String applyStart, String applyEnd,
			List<CourseCreateRequest> courses) {
		return new RoundCreateRequest(2028, LocalDate.parse(start), LocalDate.parse(end), LocalDate.parse(applyStart),
				LocalDate.parse(applyEnd), courses, null);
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

	// ---- 기간·코스 수정 (11/17 미팅) ----

	private static final CourseUpdateRequest FULL_UPDATE = new CourseUpdateRequest("풀코스", false, 0, 120, 25, 1);

	private Course courseIn(Round round, long id, boolean family) {
		Course c = Course.create(round, "풀코스", family, 0, 140, 30, 1);
		ReflectionTestUtils.setField(c, "id", id);
		when(courseRepository.findById(id)).thenReturn(Optional.of(c));
		return c;
	}

	private Round lockedRound(long id, int year) {
		Round r = round(id, year);
		when(roundRepository.findByIdForUpdate(id)).thenReturn(Optional.of(r));
		return r;
	}

	@Test
	@DisplayName("끝난 회차는 기간 수정·코스 추가 409, 바꾸지 않음")
	void endedRoundLocked() {
		Round old = lockedRound(1L, 2026); // 2026-11-30 종료
		RoundUpdateRequest period = new RoundUpdateRequest(LocalDate.of(2026, 1, 4), LocalDate.of(2026, 12, 31),
				LocalDate.of(2026, 3, 2), LocalDate.of(2026, 6, 30), "시상");
		assertThatThrownBy(() -> service.update(1L, 1L, period)).hasMessageContaining("운영이 끝난 회차");
		assertThatThrownBy(() -> service.addCourse(1L, 1L, COURSES.get(0))).hasMessageContaining("운영이 끝난 회차");
		assertThat(old.getEndDate()).isEqualTo(LocalDate.of(2026, 11, 30));
		verify(courseRepository, never()).saveAndFlush(any());
	}

	@Test
	@DisplayName("기간 수정: 날짜 순서가 틀리면 INVALID_DATES, 바꾸지 않음")
	void periodDates() {
		Round r = lockedRound(2L, 2027);
		RoundUpdateRequest bad = new RoundUpdateRequest(LocalDate.of(2027, 1, 4), LocalDate.of(2027, 11, 30),
				LocalDate.of(2027, 3, 2), LocalDate.of(2027, 12, 1), "시상");
		assertThatThrownBy(() -> service.update(1L, 2L, bad)).hasMessageContaining("운영 종료일");
		assertThat(r.getApplyEnd()).isNull();
	}

	@Test
	@DisplayName("코스 추가: 같은 이름이면 400, 20개면 409")
	void addCourseRules() {
		lockedRound(2L, 2027);
		when(courseRepository.existsByRoundIdAndName(2L, "풀코스")).thenReturn(true);
		assertThatThrownBy(() -> service.addCourse(1L, 2L, new CourseCreateRequest(" 풀코스 ", false, 0, 1, 1)))
				.hasMessageContaining("같은 이름의 코스");
		when(courseRepository.countByRoundId(2L)).thenReturn(20L);
		assertThatThrownBy(() -> service.addCourse(1L, 2L, COURSES.get(1))).hasMessageContaining("20개까지");
		verify(courseRepository, never()).saveAndFlush(any());
	}

	@Test
	@DisplayName("코스 수정: 신청자가 있으면 기준은 바뀌고, 가족 여부 변경은 409")
	void updateCourseWithEnrollments() {
		Round r = lockedRound(2L, 2027);
		Course c = courseIn(r, 7L, false);
		when(courseRepository.countEnrollments(7L)).thenReturn(3L);

		assertThat(service.updateCourse(1L, 7L, FULL_UPDATE).enrollmentCount()).isEqualTo(3);
		assertThat(c.getTargetBooks()).isEqualTo(120);

		CourseUpdateRequest toFamily = new CourseUpdateRequest("풀코스", true, 0, 120, 25, 1);
		assertThatThrownBy(() -> service.updateCourse(1L, 7L, toFamily)).hasMessageContaining("가족 코스 여부");
		assertThat(c.isFamily()).isFalse();
	}

	@Test
	@DisplayName("코스 수정: 신청자가 없으면 가족 여부도 바뀜")
	void updateCourseFamilyWithoutEnrollments() {
		Round r = lockedRound(2L, 2027);
		Course c = courseIn(r, 7L, false);
		service.updateCourse(1L, 7L, new CourseUpdateRequest("풀코스(가족)", true, 0, 120, 25, 2));
		assertThat(c.isFamily()).isTrue();
		assertThat(c.getName()).isEqualTo("풀코스(가족)");
	}

	@Test
	@DisplayName("코스 삭제: 신청자·코스 변경 이력이 있거나 마지막 코스면 409, 지우지 않음")
	void deleteCourseRules() {
		Round r = lockedRound(2L, 2027);
		courseIn(r, 7L, false);

		when(courseRepository.countEnrollments(7L)).thenReturn(1L);
		assertThatThrownBy(() -> service.deleteCourse(1L, 7L)).hasMessageContaining("삭제할 수 없습니다");

		when(courseRepository.countEnrollments(7L)).thenReturn(0L);
		when(courseRepository.countCourseChanges(7L)).thenReturn(1L);
		assertThatThrownBy(() -> service.deleteCourse(1L, 7L)).hasMessageContaining("삭제할 수 없습니다");

		when(courseRepository.countCourseChanges(7L)).thenReturn(0L);
		when(courseRepository.countByRoundId(2L)).thenReturn(1L);
		assertThatThrownBy(() -> service.deleteCourse(1L, 7L)).hasMessageContaining("1개 이상");

		verify(courseRepository, never()).delete(any());
	}

	// ---- 시상 안내 (F-0204) ----

	@Test
	@DisplayName("시상 안내: 줄바꿈은 \\n으로, 앞뒤 공백 제거, 비우면 null로 저장")
	void awardTextNormalized() {
		Round r = lockedRound(2L, 2027);
		RoundUpdateRequest req = new RoundUpdateRequest(LocalDate.of(2027, 1, 4), LocalDate.of(2027, 11, 30),
				LocalDate.of(2027, 3, 2), LocalDate.of(2027, 6, 30), "  우수 서평자: 상장\r\n완주자: 인증서  ");
		assertThat(service.update(1L, 2L, req).awardText()).isEqualTo("우수 서평자: 상장\n완주자: 인증서");
		assertThat(r.getAwardText()).isEqualTo("우수 서평자: 상장\n완주자: 인증서");

		RoundUpdateRequest blank = new RoundUpdateRequest(LocalDate.of(2027, 1, 4), LocalDate.of(2027, 11, 30),
				LocalDate.of(2027, 3, 2), LocalDate.of(2027, 6, 30), "   ");
		service.update(1L, 2L, blank);
		assertThat(r.getAwardText()).isNull();
	}

	@Test
	@DisplayName("시상 안내 문자 규칙: 줄바꿈·탭은 허용, < > 와 다른 제어문자는 거부")
	void awardTextPattern() {
		java.util.regex.Pattern p = java.util.regex.Pattern.compile(com.dobong.dobong.round.dto.AwardText.ALLOWED);
		assertThat(p.matcher("우수 서평자(17명): 3만 원\n완주자\r\n\t인증서").matches()).isTrue();
		assertThat(p.matcher("<script>").matches()).isFalse();
		assertThat(p.matcher("a\u0000b").matches()).isFalse();
	}
}
