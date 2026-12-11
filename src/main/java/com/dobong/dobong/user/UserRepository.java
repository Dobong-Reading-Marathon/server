package com.dobong.dobong.user;

import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<User, Long> {

	/** phone은 PhoneNumbers로 정리한 값을 넣음. */
	boolean existsByPhone(String phone);

	/** phone은 PhoneNumbers로 정리한 값을 넣음. 아이디 찾기에서 사용 */
	Optional<User> findByPhone(String phone);

	/** loginId는 LoginIds로 정리한 값(소문자)을 넣음. */
	boolean existsByLoginId(String loginId);

	/** loginId는 LoginIds로 정리한 값(소문자)을 넣음. */
	Optional<User> findByLoginId(String loginId);

	/**
	 * 로그인 실패 1회 기록
	 *
	 * 읽고 → 더하고 → 저장하는 방식은 동시에 여러 요청이 오면 횟수가 덜 세어져 잠금을 피할 수 있어서,
	 * DB에서 UPDATE 한 번으로 셈.
	 * 잠금이 이미 풀린 계정이면 1회부터 다시 셈. maxAttempts번째 실패면 lockUntil까지 잠금.
	 */
	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query(value = """
			UPDATE users SET
			    failed_login_count = CASE
			        WHEN locked_until IS NOT NULL AND locked_until <= CAST(:now AS timestamptz) THEN 1
			        ELSE failed_login_count + 1 END,
			    locked_until = CASE
			        WHEN locked_until IS NOT NULL AND locked_until <= CAST(:now AS timestamptz) THEN NULL
			        WHEN failed_login_count + 1 >= :maxAttempts THEN CAST(:lockUntil AS timestamptz)
			        ELSE locked_until END
			WHERE id = :id
			""", nativeQuery = true)
	int recordLoginFailure(@Param("id") Long id, @Param("now") Instant now,
			@Param("maxAttempts") int maxAttempts, @Param("lockUntil") Instant lockUntil);

	// 로그인 성공 시 실패 기록 초기화
	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query(value = "UPDATE users SET failed_login_count = 0, locked_until = NULL WHERE id = :id", nativeQuery = true)
	int resetLoginFailures(@Param("id") Long id);
}
