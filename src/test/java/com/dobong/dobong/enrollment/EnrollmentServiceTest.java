package com.dobong.dobong.enrollment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.dobong.dobong.common.ApiException;
import com.dobong.dobong.enrollment.dto.EnrollmentResponse;
import com.dobong.dobong.round.Course;
import com.dobong.dobong.round.CourseRepository;
import com.dobong.dobong.round.Round;
import com.dobong.dobong.round.RoundService;
import com.dobong.dobong.user.User;
import com.dobong.dobong.user.UserRepository;
import java.time.Duration;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;

class EnrollmentServiceTest {

	// 한국 시간 2027-03-01 00:30 (UTC로는 2월 28일). 날짜를 한국 기준으로 보는지 확인
	private static final Instant NOW = Instant.parse("2027-02-28T15:30:00Z");
	private static final Long USER_ID = 7L;

	private final EnrollmentRepository enrollmentRepository = mock(EnrollmentRepository.class);
	private final CourseRepository courseRepository = mock(CourseRepository.class);
	private final EnrollmentCourseChangeRepository courseChangeRepository = mock(EnrollmentCourseChangeRepository.class);
	private final RoundService roundService = mock(RoundService.class);
	private final UserRepository userRepository = mock(UserRepository.class);
	private final FamilyQueryRepository familyQueryRepository = mock(FamilyQueryRepository.class);
	// 테스트를 위해 가족 최대 3명, 대표 확인 시도 3번
	private final EnrollmentService service = new EnrollmentService(enrollmentRepository, courseChangeRepository,
			courseRepository, roundService, userRepository, familyQueryRepository,
			new FamilyProperties(3, 3, Duration.ofHours(1)), Clock.fixed(NOW, ZoneId.of("Asia/Seoul")));

	// 가족 코스가 아닐 때 보내는 빈 가족 선택
	private static final FamilyChoice NONE = new FamilyChoice(null, null, null);

	private Round round;
	private Course course;

	@BeforeEach
	void setUp() {
		// 신청 기간 2027-03-01 ~ 06-30
		round = Round.create(2027, 1, LocalDate.of(2027, 1, 5), LocalDate.of(2027, 11, 30),
				LocalDate.of(2027, 3, 1), LocalDate.of(2027, 6, 30));
		ReflectionTestUtils.setField(round, "id", 10L);
		course = Course.create(round, "걷기코스", false, 3500, 10, 3, 1);
		ReflectionTestUtils.setField(course, "id", 100L);
		when(courseRepository.findById(100L)).thenReturn(Optional.of(course));
		when(enrollmentRepository.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));
	}

	@Test
	@DisplayName("신청하면 로그인한 회원·코스의 회차로 ACTIVE 참가가 저장된다 (한국 날짜 기준 신청 첫날)")
	void enroll() {
		EnrollmentResponse res = service.enroll(USER_ID, 100L, NONE);

		ArgumentCaptor<Enrollment> saved = ArgumentCaptor.forClass(Enrollment.class);
		verify(enrollmentRepository).saveAndFlush(saved.capture());
		assertThat(saved.getValue().getUserId()).isEqualTo(USER_ID);
		assertThat(saved.getValue().getRound()).isSameAs(round);
		assertThat(saved.getValue().getStatus()).isEqualTo(EnrollmentStatus.ACTIVE);
		assertThat(res.roundId()).isEqualTo(10L);
		assertThat(res.course().name()).isEqualTo("걷기코스");
		assertThat(res.createdAt()).isEqualTo(NOW);
	}

	@Test
	@DisplayName("없는 코스면 404")
	void courseNotFound() {
		when(courseRepository.findById(999L)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.enroll(USER_ID, 999L, NONE))
				.isInstanceOf(ApiException.class).hasFieldOrPropertyWithValue("code", "COURSE_NOT_FOUND");
	}

	@Test
	@DisplayName("신청 기간이 아니면 400이고 저장하지 않는다")
	void applyClosed() {
		Round closed = Round.create(2026, 1, LocalDate.of(2026, 1, 5), LocalDate.of(2026, 11, 30),
				LocalDate.of(2026, 2, 2), LocalDate.of(2026, 6, 30));
		Course old = Course.create(closed, "걷기코스", false, 3500, 10, 3, 1);
		when(courseRepository.findById(200L)).thenReturn(Optional.of(old));

		assertThatThrownBy(() -> service.enroll(USER_ID, 200L, NONE))
				.isInstanceOf(ApiException.class).hasFieldOrPropertyWithValue("code", "APPLY_CLOSED");
		verify(enrollmentRepository, never()).saveAndFlush(any());
	}

	@Test
	@DisplayName("이미 이 회차에 참가했으면 409")
	void alreadyEnrolled() {
		when(enrollmentRepository.existsByUserIdAndRoundId(USER_ID, 10L)).thenReturn(true);

		assertThatThrownBy(() -> service.enroll(USER_ID, 100L, NONE))
				.isInstanceOf(ApiException.class).hasFieldOrPropertyWithValue("code", "ALREADY_ENROLLED");
		verify(enrollmentRepository, never()).saveAndFlush(any());
	}

	@Test
	@DisplayName("동시에 두 번 눌러 DB UNIQUE에 걸려도 409 (500이 아님)")
	void concurrentDuplicate() {
		when(enrollmentRepository.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("dup"));

		assertThatThrownBy(() -> service.enroll(USER_ID, 100L, NONE))
				.isInstanceOf(ApiException.class).hasFieldOrPropertyWithValue("code", "ALREADY_ENROLLED");
	}

	@Test
	@DisplayName("현재 회차의 내 참가를 돌려주고, 없으면 빈 값")
	void current() {
		when(roundService.findCurrentRound()).thenReturn(Optional.of(round));
		when(enrollmentRepository.findByUserIdAndRoundId(USER_ID, 10L))
				.thenReturn(Optional.of(Enrollment.create(USER_ID, course, NOW)));

		assertThat(service.current(USER_ID)).isPresent();
		assertThat(service.current(8L)).isEmpty();
	}

	@Test
	@DisplayName("회차가 하나도 없으면 404")
	void noRound() {
		when(roundService.findCurrentRound()).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.current(USER_ID))
				.isInstanceOf(ApiException.class).hasFieldOrPropertyWithValue("code", "ROUND_NOT_FOUND");
	}

	// ------------------------------------------------------------ [F-0202] 코스 변경

	private Enrollment myEnrollment() {
		Enrollment e = Enrollment.create(USER_ID, course, NOW);
		ReflectionTestUtils.setField(e, "id", 500L);
		when(enrollmentRepository.findMineForUpdate(500L, USER_ID)).thenReturn(Optional.of(e));
		return e;
	}

	private Course otherCourse(Round r, long id) {
		Course c = Course.create(r, "하프코스", false, 17500, 50, 10, 3);
		ReflectionTestUtils.setField(c, "id", id);
		when(courseRepository.findById(id)).thenReturn(Optional.of(c));
		return c;
	}

	@Test
	@DisplayName("코스 변경: 같은 회차 코스로 바뀌고 이력이 남는다 (기록은 참가에 붙어 있어 그대로)")
	void changeCourse() {
		Enrollment e = myEnrollment();
		otherCourse(round, 101L);

		EnrollmentResponse res = service.changeCourse(USER_ID, 500L, 101L, NONE);

		assertThat(e.getCourse().getId()).isEqualTo(101L);
		assertThat(res.course().name()).isEqualTo("하프코스");
		assertThat(res.id()).isEqualTo(500L);
		ArgumentCaptor<EnrollmentCourseChange> history = ArgumentCaptor.forClass(EnrollmentCourseChange.class);
		verify(courseChangeRepository).save(history.capture());
		assertThat(history.getValue().getFromCourseId()).isEqualTo(100L);
		assertThat(history.getValue().getToCourseId()).isEqualTo(101L);
		assertThat(history.getValue().getChangedAt()).isEqualTo(NOW);
	}

	@Test
	@DisplayName("코스 변경: 지금과 같은 코스면 그대로 200, 이력 없음")
	void changeToSameCourse() {
		myEnrollment();

		assertThat(service.changeCourse(USER_ID, 500L, 100L, NONE).course().name()).isEqualTo("걷기코스");
		verify(courseChangeRepository, never()).save(any());
	}

	@Test
	@DisplayName("코스 변경: 남의 참가·없는 참가 404, 없는 코스 404, 다른 회차 코스 400")
	void changeCourseNotFoundOrOtherRound() {
		when(enrollmentRepository.findMineForUpdate(999L, USER_ID)).thenReturn(Optional.empty());
		assertThatThrownBy(() -> service.changeCourse(USER_ID, 999L, 100L, NONE))
				.isInstanceOf(ApiException.class).hasFieldOrPropertyWithValue("code", "ENROLLMENT_NOT_FOUND");

		myEnrollment();
		when(courseRepository.findById(998L)).thenReturn(Optional.empty());
		assertThatThrownBy(() -> service.changeCourse(USER_ID, 500L, 998L, NONE))
				.isInstanceOf(ApiException.class).hasFieldOrPropertyWithValue("code", "COURSE_NOT_FOUND");

		Round other = Round.create(2026, 99, LocalDate.of(2026, 1, 1), LocalDate.of(2027, 12, 31),
				LocalDate.of(2026, 1, 1), LocalDate.of(2027, 12, 31));
		ReflectionTestUtils.setField(other, "id", 11L);
		otherCourse(other, 200L);
		assertThatThrownBy(() -> service.changeCourse(USER_ID, 500L, 200L, NONE))
				.isInstanceOf(ApiException.class).hasFieldOrPropertyWithValue("code", "COURSE_NOT_IN_ROUND");
		verify(courseChangeRepository, never()).save(any());
	}

	@Test
	@DisplayName("코스 변경: 완주 확정이면 409, 신청 기간이 끝났으면 400")
	void changeCourseCompletedOrClosed() {
		Enrollment e = myEnrollment();
		otherCourse(round, 101L);
		ReflectionTestUtils.setField(e, "status", EnrollmentStatus.COMPLETED);
		assertThatThrownBy(() -> service.changeCourse(USER_ID, 500L, 101L, NONE))
				.isInstanceOf(ApiException.class).hasFieldOrPropertyWithValue("code", "ENROLLMENT_COMPLETED");

		ReflectionTestUtils.setField(e, "status", EnrollmentStatus.ACTIVE);
		ReflectionTestUtils.setField(round, "applyEnd", LocalDate.of(2027, 2, 28));
		assertThatThrownBy(() -> service.changeCourse(USER_ID, 500L, 101L, NONE))
				.isInstanceOf(ApiException.class).hasFieldOrPropertyWithValue("code", "APPLY_CLOSED");
		assertThat(e.getCourse().getId()).isEqualTo(100L);
		verify(courseChangeRepository, never()).save(any());
	}
	// ------------------------------------------------------------ [F-0203] 가족 풀코스

	private static final Long LEADER_USER_ID = 8L;

	private Course familyCourse() {
		Course c = Course.create(round, "풀코스(42km, 가족)", true, 0, 140, 30, 5);
		ReflectionTestUtils.setField(c, "id", 105L);
		when(courseRepository.findById(105L)).thenReturn(Optional.of(c));
		return c;
	}

	// 아이디 leader01, 이름 김대표인 회원이 가족 코스에 대표로 신청해 둔 상태
	private Enrollment leaderEnrollment(Course family) {
		User leaderUser = User.create("leader01", "김대표", "01011112222", "hash", "D1", false, 3, NOW);
		ReflectionTestUtils.setField(leaderUser, "id", LEADER_USER_ID);
		when(userRepository.findByLoginId("leader01")).thenReturn(Optional.of(leaderUser));
		Enrollment leader = Enrollment.create(LEADER_USER_ID, family, NOW);
		ReflectionTestUtils.setField(leader, "id", 600L);
		leader.setFamily(FamilyRole.LEADER, null);
		when(enrollmentRepository.findByUserIdAndRoundIdForUpdate(LEADER_USER_ID, 10L)).thenReturn(Optional.of(leader));
		return leader;
	}

	private Enrollment savedEnrollment() {
		ArgumentCaptor<Enrollment> saved = ArgumentCaptor.forClass(Enrollment.class);
		verify(enrollmentRepository).saveAndFlush(saved.capture());
		return saved.getValue();
	}

	@Test
	@DisplayName("가족 코스: 역할 없이 신청하면 400 FAMILY_ROLE_REQUIRED, 구성원인데 대표 아이디·이름이 없으면 400 FAMILY_LEADER_REQUIRED")
	void familyRoleAndLeaderRequired() {
		familyCourse();

		assertThatThrownBy(() -> service.enroll(USER_ID, 105L, NONE))
				.isInstanceOf(ApiException.class).hasFieldOrPropertyWithValue("code", "FAMILY_ROLE_REQUIRED");
		assertThatThrownBy(() -> service.enroll(USER_ID, 105L, new FamilyChoice(FamilyRole.MEMBER, "leader01", " ")))
				.isInstanceOf(ApiException.class).hasFieldOrPropertyWithValue("code", "FAMILY_LEADER_REQUIRED");
		verify(enrollmentRepository, never()).saveAndFlush(any());
	}

	@Test
	@DisplayName("가족 코스: 대표로 신청하면 LEADER, 대표 연결 없음")
	void enrollAsLeader() {
		familyCourse();
		when(enrollmentRepository.saveAndFlush(any())).thenAnswer(inv -> {
			// 타입을 정해 두지 않으면 setField(Class, ...)가 골라져 ClassCastException
			Enrollment e = inv.getArgument(0);
			ReflectionTestUtils.setField(e, "id", 700L);
			return e;
		});
		when(familyQueryRepository.nameOf(700L)).thenReturn(Optional.of("홍길동"));

		EnrollmentResponse res = service.enroll(USER_ID, 105L, new FamilyChoice(FamilyRole.LEADER, "leader01", "김대표"));

		Enrollment saved = savedEnrollment();
		assertThat(saved.getFamilyRole()).isEqualTo(FamilyRole.LEADER);
		assertThat(saved.getFamilyLeaderEnrollmentId()).isNull();
		assertThat(res.family().role()).isEqualTo(FamilyRole.LEADER);
		assertThat(res.family().leaderName()).isEqualTo("홍길동");
		assertThat(res.family().memberNames()).isEmpty();
		assertThat(res.family().size()).isEqualTo(1);
		assertThat(res.family().maxSize()).isEqualTo(3);
	}

	@Test
	@DisplayName("가족 코스: 대표 아이디(대소문자·공백 무시)와 이름이 맞으면 MEMBER로 대표에 연결, 응답에 이름만")
	void enrollAsMember() {
		Course family = familyCourse();
		leaderEnrollment(family);
		when(familyQueryRepository.nameOf(600L)).thenReturn(Optional.of("김대표"));
		when(familyQueryRepository.memberNames(600L)).thenReturn(List.of("홍길동"));

		EnrollmentResponse res = service.enroll(USER_ID, 105L,
				new FamilyChoice(FamilyRole.MEMBER, " Leader01 ", " 김대표 "));

		Enrollment saved = savedEnrollment();
		assertThat(saved.getFamilyRole()).isEqualTo(FamilyRole.MEMBER);
		assertThat(saved.getFamilyLeaderEnrollmentId()).isEqualTo(600L);
		assertThat(res.family().leaderName()).isEqualTo("김대표");
		assertThat(res.family().memberNames()).containsExactly("홍길동");
		assertThat(res.family().size()).isEqualTo(2);
		assertThat(res.family().leaderMissing()).isFalse();
	}

	@Test
	@DisplayName("가족 코스: 이름이 다르거나, 없는 아이디, 대표가 아닌 사람, 다른 코스, 자기 자신이면 모두 같은 400 FAMILY_LEADER_NOT_FOUND")
	void leaderNotFound() {
		Course family = familyCourse();
		Enrollment leader = leaderEnrollment(family);
		// 시도 한도(3번)에 걸리지 않게 경우마다 다른 회원으로 신청
		assertLeaderNotFound(20L, new FamilyChoice(FamilyRole.MEMBER, "leader01", "이대표"));
		assertLeaderNotFound(21L, new FamilyChoice(FamilyRole.MEMBER, "nobody99", "김대표"));

		leader.setFamily(FamilyRole.MEMBER, 601L);
		assertLeaderNotFound(22L, new FamilyChoice(FamilyRole.MEMBER, "leader01", "김대표"));

		leader.setFamily(FamilyRole.LEADER, null);
		ReflectionTestUtils.setField(leader, "course", course);
		assertLeaderNotFound(23L, new FamilyChoice(FamilyRole.MEMBER, "leader01", "김대표"));

		ReflectionTestUtils.setField(leader, "course", family);
		assertLeaderNotFound(LEADER_USER_ID, new FamilyChoice(FamilyRole.MEMBER, "leader01", "김대표"));
		verify(enrollmentRepository, never()).saveAndFlush(any());
	}

	private void assertLeaderNotFound(Long userId, FamilyChoice choice) {
		assertThatThrownBy(() -> service.enroll(userId, 105L, choice))
				.isInstanceOf(ApiException.class).hasFieldOrPropertyWithValue("code", "FAMILY_LEADER_NOT_FOUND")
				.hasMessageNotContaining("leader01");
	}

	@Test
	@DisplayName("가족 코스: 대표 확인은 회원마다 한도(3번)를 넘으면 429, 다른 회원은 영향 없음")
	void leaderCheckRateLimited() {
		Course family = familyCourse();
		leaderEnrollment(family);
		FamilyChoice wrong = new FamilyChoice(FamilyRole.MEMBER, "leader01", "이대표");
		for (int i = 0; i < 3; i++) {
			assertThatThrownBy(() -> service.enroll(USER_ID, 105L, wrong))
					.hasFieldOrPropertyWithValue("code", "FAMILY_LEADER_NOT_FOUND");
		}

		assertThatThrownBy(() -> service.enroll(USER_ID, 105L, new FamilyChoice(FamilyRole.MEMBER, "leader01", "김대표")))
				.isInstanceOf(ApiException.class).hasFieldOrPropertyWithValue("code", "TOO_MANY_REQUESTS");
		service.enroll(9L, 105L, new FamilyChoice(FamilyRole.MEMBER, "leader01", "김대표"));
		assertThat(savedEnrollment().getFamilyLeaderEnrollmentId()).isEqualTo(600L);
	}

	@Test
	@DisplayName("가족 코스: 대표 포함 최대 인원(3명)이 차면 409 FAMILY_FULL")
	void familyFull() {
		Course family = familyCourse();
		leaderEnrollment(family);
		when(enrollmentRepository.countByFamilyLeaderEnrollmentId(600L)).thenReturn(2L);

		assertThatThrownBy(() -> service.enroll(USER_ID, 105L, new FamilyChoice(FamilyRole.MEMBER, "leader01", "김대표")))
				.isInstanceOf(ApiException.class).hasFieldOrPropertyWithValue("code", "FAMILY_FULL");
		verify(enrollmentRepository, never()).saveAndFlush(any());
	}

	@Test
	@DisplayName("가족 코스가 아니면 가족 칸을 보내도 무시하고 역할 없음")
	void familyFieldsIgnoredForOtherCourse() {
		EnrollmentResponse res = service.enroll(USER_ID, 100L, new FamilyChoice(FamilyRole.MEMBER, "leader01", "김대표"));

		assertThat(savedEnrollment().getFamilyRole()).isNull();
		assertThat(res.family()).isNull();
	}

	@Test
	@DisplayName("코스 변경: 구성원이 있는 대표는 다른 코스·구성원으로 못 바꿈 409, 구성원이 없으면 바뀌고 역할이 지워짐")
	void leaderWithMembersCannotLeave() {
		Course family = familyCourse();
		Enrollment e = myEnrollment();
		ReflectionTestUtils.setField(e, "course", family);
		e.setFamily(FamilyRole.LEADER, null);
		when(enrollmentRepository.countByFamilyLeaderEnrollmentId(500L)).thenReturn(1L);

		assertThatThrownBy(() -> service.changeCourse(USER_ID, 500L, 100L, NONE))
				.isInstanceOf(ApiException.class).hasFieldOrPropertyWithValue("code", "FAMILY_HAS_MEMBERS");
		assertThat(e.getCourse().getId()).isEqualTo(105L);

		when(enrollmentRepository.countByFamilyLeaderEnrollmentId(500L)).thenReturn(0L);
		service.changeCourse(USER_ID, 500L, 100L, NONE);
		assertThat(e.getCourse().getId()).isEqualTo(100L);
		assertThat(e.getFamilyRole()).isNull();
	}

	@Test
	@DisplayName("코스 변경: 대표가 대표로 그대로면 이력 없이 200, 구성원이 다른 코스로 바꾸면 대표 연결이 지워짐")
	void familyChangeCourse() {
		Course family = familyCourse();
		Enrollment e = myEnrollment();
		ReflectionTestUtils.setField(e, "course", family);
		e.setFamily(FamilyRole.LEADER, null);
		service.changeCourse(USER_ID, 500L, 105L, new FamilyChoice(FamilyRole.LEADER, null, null));
		verify(courseChangeRepository, never()).save(any());

		e.setFamily(FamilyRole.MEMBER, 600L);
		service.changeCourse(USER_ID, 500L, 100L, NONE);
		assertThat(e.getFamilyRole()).isNull();
		assertThat(e.getFamilyLeaderEnrollmentId()).isNull();
		verify(courseChangeRepository).save(any());
	}

	@Test
	@DisplayName("코스 변경: 대표가 탈퇴한 구성원(대표 없음)은 다른 대표를 적어 같은 코스 안에서 다시 연결")
	void relinkMemberWithoutLeader() {
		Course family = familyCourse();
		leaderEnrollment(family);
		Enrollment e = myEnrollment();
		ReflectionTestUtils.setField(e, "course", family);
		e.setFamily(FamilyRole.MEMBER, null);
		when(enrollmentRepository.findByUserIdAndRoundId(USER_ID, 10L)).thenReturn(Optional.of(e));

		when(roundService.findCurrentRound()).thenReturn(Optional.of(round));
		EnrollmentResponse before = service.current(USER_ID).orElseThrow();
		assertThat(before.family().leaderMissing()).isTrue();

		service.changeCourse(USER_ID, 500L, 105L, new FamilyChoice(FamilyRole.MEMBER, "leader01", "김대표"));
		assertThat(e.getFamilyLeaderEnrollmentId()).isEqualTo(600L);
		verify(courseChangeRepository, never()).save(any());
	}
}
