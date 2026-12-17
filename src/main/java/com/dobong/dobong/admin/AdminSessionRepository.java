package com.dobong.dobong.admin;

import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AdminSessionRepository extends JpaRepository<AdminSession, Long> {

	Optional<AdminSession> findByTokenHash(String tokenHash);

	// 이 관리자의 세션 모두 삭제 (사용 중지, 비밀번호 초기화)
	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query("DELETE FROM AdminSession s WHERE s.adminId = :adminId")
	int deleteAllByAdminId(@Param("adminId") Long adminId);

	// 이 관리자의 세션 중 keepId만 남기고 삭제 (내 비밀번호를 바꿀 때 다른 기기 로그아웃)
	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query("DELETE FROM AdminSession s WHERE s.adminId = :adminId AND s.id <> :keepId")
	int deleteOthers(@Param("adminId") Long adminId, @Param("keepId") Long keepId);

	// 만료된 세션 정리 (로그인할 때 호출)
	@Modifying
	@Query("DELETE FROM AdminSession s WHERE s.expiresAt <= :now")
	int deleteAllExpired(@Param("now") Instant now);
}
