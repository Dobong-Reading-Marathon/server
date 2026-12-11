package com.dobong.dobong.round;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.EncodedResource;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.transaction.annotation.Transactional;

/**
 * V9(가족 풀코스 삭제) SQL을 시험 데이터에 다시 실행해 본다.
 * - 이미 실행된 마이그레이션이라, 가족 코스와 신청을 직접 넣고 같은 SQL을 한 번 더 돌린다
 * - 테스트가 끝나면 되돌린다 (@Transactional). 로컬 DB 필요
 */
@SpringBootTest
@Transactional
class FamilyCourseRemovalMigrationTest {

	private static final String V9 = "db/migration/V9__remove_family_course.sql";

	@Autowired
	private JdbcTemplate jdbc;

	@Test
	@DisplayName("가족 코스 신청은 같은 회차 풀코스(개인)으로 옮기고 가족 코스는 지운다")
	void movesEnrollmentAndDeletes() {
		// 다른 테스트, 시연 데이터와 겹치지 않는 연도
		long roundId = insert("INSERT INTO rounds (round_no, year, start_date, end_date) VALUES (1, 2991, '2027-01-05', '2027-11-30') RETURNING id");
		long personal = insertCourse(roundId, "풀코스(개인)", false);
		long family = insertCourse(roundId, "풀코스(가족)", true);
		long userId = insertUser("01070000911");
		long enrollmentId = insert("INSERT INTO enrollments (user_id, round_id, course_id) VALUES (?, ?, ?) RETURNING id",
				userId, roundId, family);

		runV9();

		assertThat(courseIdOf(enrollmentId)).isEqualTo(personal);
		assertThat(countCourse(family)).isZero();
		assertThat(countCourse(personal)).isEqualTo(1);
	}

	@Test
	@DisplayName("신청이 없는 가족 코스는 바로 지운다")
	void deletesUnused() {
		long roundId = insert("INSERT INTO rounds (round_no, year, start_date, end_date) VALUES (1, 2990, '2027-01-05', '2027-11-30') RETURNING id");
		insertCourse(roundId, "풀코스(개인)", false);
		long family = insertCourse(roundId, "풀코스(가족)", true);

		runV9();

		assertThat(countCourse(family)).isZero();
	}

	@Test
	@DisplayName("옮길 풀코스(개인)이 없으면 신청과 가족 코스를 그대로 둔다 (데이터를 지우지 않음)")
	void keepsWhenNoPersonalCourse() {
		long roundId = insert("INSERT INTO rounds (round_no, year, start_date, end_date) VALUES (1, 2989, '2027-01-05', '2027-11-30') RETURNING id");
		long family = insertCourse(roundId, "풀코스(가족)", true);
		long userId = insertUser("01070000912");
		long enrollmentId = insert("INSERT INTO enrollments (user_id, round_id, course_id) VALUES (?, ?, ?) RETURNING id",
				userId, roundId, family);

		runV9();

		assertThat(courseIdOf(enrollmentId)).isEqualTo(family);
		assertThat(countCourse(family)).isEqualTo(1);
	}

	@Test
	@DisplayName("마이그레이션 뒤 DB에 가족 코스가 하나도 없다 (V6, 시연 회차 포함)")
	void noFamilyCourseLeft() {
		Integer count = jdbc.queryForObject("SELECT count(*) FROM courses WHERE is_family = TRUE", Integer.class);
		assertThat(count).isZero();
	}

	private void runV9() {
		// 테스트 트랜잭션과 같은 연결에서 실행해야 끝나고 되돌려짐
		jdbc.execute((ConnectionCallback<Void>) con -> {
			ScriptUtils.executeSqlScript(con, new EncodedResource(new ClassPathResource(V9), StandardCharsets.UTF_8));
			return null;
		});
	}

	private long insertCourse(long roundId, String name, boolean family) {
		return insert("INSERT INTO courses (round_id, name, is_family, target_pages, target_reviews, target_books) VALUES (?, ?, ?, 42195, 15, 120) RETURNING id",
				roundId, name, family);
	}

	private long insertUser(String phone) {
		return insert("INSERT INTO users (name, phone, login_id, password_hash, privacy_agreed_at, privacy_agreed_version) VALUES ('가족삭제시험', ?, 't' || ?, 'x', now(), 1) RETURNING id",
				phone, phone);
	}

	private long courseIdOf(long enrollmentId) {
		return jdbc.queryForObject("SELECT course_id FROM enrollments WHERE id = ?", Long.class, enrollmentId);
	}

	private int countCourse(long courseId) {
		return jdbc.queryForObject("SELECT count(*) FROM courses WHERE id = ?", Integer.class, courseId);
	}

	private long insert(String sql, Object... args) {
		return jdbc.queryForObject(sql, Long.class, args);
	}
}
