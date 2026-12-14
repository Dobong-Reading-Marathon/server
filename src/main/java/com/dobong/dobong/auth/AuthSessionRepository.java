package com.dobong.dobong.auth;

import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AuthSessionRepository extends JpaRepository<AuthSession, Long> {

	Optional<AuthSession> findByTokenHash(String tokenHash);

	// 이 회원의 세션 모두 삭제 (관리자가 비밀번호를 초기화할 때)
	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query("DELETE FROM AuthSession s WHERE s.userId = :userId")
	int deleteAllByUserId(@Param("userId") Long userId);

	// 이 회원의 세션 중 keepId만 남기고 삭제 (참가자가 비밀번호를 바꿀 때 다른 기기 로그아웃)
	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query("DELETE FROM AuthSession s WHERE s.userId = :userId AND s.id <> :keepId")
	int deleteOthers(@Param("userId") Long userId, @Param("keepId") Long keepId);

	// 만료된 세션 정리 (로그인할 때 호출)
	@Modifying
	@Query("DELETE FROM AuthSession s WHERE s.expiresAt <= :now")
	int deleteAllExpired(@Param("now") Instant now);
}
