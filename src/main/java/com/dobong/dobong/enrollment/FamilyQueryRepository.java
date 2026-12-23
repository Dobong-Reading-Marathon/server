package com.dobong.dobong.enrollment;

import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 가족 풀코스 화면에 보여 줄 이름 조회 (F-0203). 이름 말고 다른 회원 정보는 꺼내지 않음
 */
@Repository
@RequiredArgsConstructor
public class FamilyQueryRepository {

	private final JdbcTemplate jdbc;

	// 참가 id의 회원 이름
	public Optional<String> nameOf(long enrollmentId) {
		return jdbc.queryForList("""
				SELECT u.name FROM enrollments e JOIN users u ON u.id = e.user_id WHERE e.id = ?""",
				String.class, enrollmentId).stream().findFirst();
	}

	// 대표에 연결된 구성원 이름. 연결된 순서
	public List<String> memberNames(long leaderEnrollmentId) {
		return jdbc.queryForList("""
				SELECT u.name FROM enrollments e JOIN users u ON u.id = e.user_id
				WHERE e.family_leader_enrollment_id = ? ORDER BY e.id""", String.class, leaderEnrollmentId);
	}
}
