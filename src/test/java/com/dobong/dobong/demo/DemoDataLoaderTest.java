package com.dobong.dobong.demo;

import static org.assertj.core.api.Assertions.assertThat;

import com.dobong.dobong.participant.Participant;
import com.dobong.dobong.participant.ParticipantFilter;
import com.dobong.dobong.participant.ParticipantService;
import com.dobong.dobong.progress.CompletionStatus;
import com.dobong.dobong.progress.ReadingProgress;
import com.dobong.dobong.progress.ReadingProgressService;
import com.dobong.dobong.round.Round;
import com.dobong.dobong.round.RoundRepository;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

/**
 * 시연 데이터가 의도한 값(집계, 집계 제외 기록, 다른 참가자들의 완주 상태)으로 들어가는지 확인한다.
 * 테스트용 회차에 넣고, 끝나면 되돌린다 (@Transactional). 실행 전에 로컬 DB가 켜져 있어야 한다.
 */
@SpringBootTest
@Transactional
class DemoDataLoaderTest {

	@Autowired
	private DemoDataLoader loader;

	@Autowired
	private RoundRepository roundRepository;

	@Autowired
	private ReadingProgressService readingProgressService;

	@Autowired
	private ParticipantService participantService;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Test
	@DisplayName("시연 참가자로 로그인할 수 있고, 집계 값이 의도한 대로 나온다")
	void loads() {
		long enrollmentId = loader.load(testRound());

		String hash = jdbcTemplate.queryForObject("SELECT password_hash FROM users WHERE phone = ?", String.class,
				DemoDataLoader.DEMO_PHONE);
		assertThat(passwordEncoder.matches(DemoDataLoader.DEMO_PASSWORD, hash)).isTrue();

		// 어린 왕자 120 + 데미안 248(겹침은 한 번) + 코스모스 1–600 = 968쪽. 완독 2권, 승인된 500자 서평 1편
		// 아몬드(소장도서 아님)와 코스모스 321–800(전체 쪽수 초과)은 집계에서 빠짐
		assertThat(readingProgressService.getProgress(enrollmentId))
				.isEqualTo(new ReadingProgress(enrollmentId, 968, 2, 1));
	}

	@Test
	@DisplayName("다시 넣어도 시연 참가자의 기록이 쌓이지 않고 새로 바뀐다")
	void reloadReplaces() {
		Round round = testRound();
		loader.load(round);
		loader.load(round);

		Integer enrollments = jdbcTemplate.queryForObject(
				"SELECT count(*) FROM enrollments e JOIN users u ON u.id = e.user_id WHERE u.phone = ?",
				Integer.class, DemoDataLoader.DEMO_PHONE);
		Integer logs = jdbcTemplate.queryForObject("""
				SELECT count(*) FROM reading_logs rl
				JOIN enrollment_books eb ON eb.id = rl.enrollment_book_id
				JOIN enrollments e ON e.id = eb.enrollment_id
				JOIN users u ON u.id = e.user_id
				WHERE u.phone = ?""", Integer.class, DemoDataLoader.DEMO_PHONE);
		Integer users = jdbcTemplate.queryForObject("SELECT count(*) FROM users WHERE phone = ?", Integer.class,
				DemoDataLoader.DEMO_PHONE);

		assertThat(users).isEqualTo(1);
		assertThat(enrollments).isEqualTo(1);
		assertThat(logs).isEqualTo(14);

		Integer allDemoEnrollments = jdbcTemplate.queryForObject(
				"SELECT count(*) FROM enrollments WHERE round_id = ?", Integer.class, round.getId());
		assertThat(allDemoEnrollments).isEqualTo(1 + DemoDataLoader.PARTICIPANTS.size());
	}

	@Test
	@DisplayName("다른 참가자들은 진행 중, 완주 승인 대기, 완주가 골고루 나온다")
	void otherParticipants() {
		Round round = testRound();
		loader.load(round);

		Map<String, Participant> byName = participantService.findAll(round.getId(), new ParticipantFilter(null, null, null))
				.stream().collect(Collectors.toMap(p -> p.row().name(), p -> p));

		assertThat(byName).hasSize(1 + DemoDataLoader.PARTICIPANTS.size());
		// 쪽수, 서평 모두 채움
		assertThat(byName.get("김하늘").completion().status()).isEqualTo(CompletionStatus.PENDING_APPROVAL);
		// 사서 승인, 인증서 번호
		assertThat(byName.get("박서연").completion().status()).isEqualTo(CompletionStatus.COMPLETED);
		assertThat(byName.get("박서연").row().certificateNo()).isNotNull();
		// 쪽수는 채웠지만 서평이 모자람
		Participant pagesOnly = byName.get("임하은");
		assertThat(pagesOnly.completion().status()).isEqualTo(CompletionStatus.IN_PROGRESS);
		assertThat(pagesOnly.completion().pages().met()).isTrue();
		assertThat(pagesOnly.completion().reviews().met()).isFalse();
		// 막 신청해서 기록 없음
		assertThat(byName.get("강수아").progress().readPages()).isZero();
		assertThat(byName.get("이도윤").completion().status()).isEqualTo(CompletionStatus.IN_PROGRESS);
	}

	@Test
	@DisplayName("가족 코스에 들어간 시연 참가자는 먼저 신청한 사람이 대표, 나머지는 구성원 (F-0203)")
	void demoFamily() {
		Round round = testRound();
		jdbcTemplate.update("""
				INSERT INTO courses (round_id, name, is_family, target_pages, target_reviews, target_books, sort_order)
				VALUES (?, '가족코스', TRUE, 500, 2, 3, 2)""", round.getId());
		loader.load(round);

		List<Map<String, Object>> family = jdbcTemplate.queryForList("""
				SELECT e.id, e.family_role, e.family_leader_enrollment_id FROM enrollments e
				JOIN courses c ON c.id = e.course_id WHERE e.round_id = ? AND c.is_family ORDER BY e.id""", round.getId());
		assertThat(family).hasSizeGreaterThan(1);
		Object leaderId = family.get(0).get("id");
		assertThat(family.get(0).get("family_role")).isEqualTo("LEADER");
		assertThat(family.subList(1, family.size())).allSatisfy(row -> {
			assertThat(row.get("family_role")).isEqualTo("MEMBER");
			assertThat(row.get("family_leader_enrollment_id")).isEqualTo(leaderId);
		});
	}

	/** 다른 테스트나 시연용 데이터와 겹치지 않는 연도. 운영 기간은 2027-01-05 ~ 2027-11-30 */
	private Round testRound() {
		Long roundId = jdbcTemplate.queryForObject(
				"INSERT INTO rounds (round_no, year, start_date, end_date) VALUES (1, 2995, '2027-01-05', '2027-11-30') RETURNING id",
				Long.class);
		jdbcTemplate.update(
				"INSERT INTO courses (round_id, name, target_pages, target_reviews, target_books) VALUES (?, '시험코스', 500, 2, 3)",
				roundId);
		return roundRepository.findById(roundId).orElseThrow();
	}
}
