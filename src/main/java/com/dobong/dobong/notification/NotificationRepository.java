package com.dobong.dobong.notification;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * 심사 결과 알림 조회·저장 (F-0407)
 */
public interface NotificationRepository extends JpaRepository<Notification, Long> {
    
    // 내 알림 목록, 최신순 (createdAt 내림차순) 조회
    List<Notification> findByUserIdOrderByCreatedAtDesc(Long userId);

    // 내 안 읽은 알림 개수 ( read = false ) 
    long countByUserIdAndReadFalse(Long userId);

    // 내 알림 한 건. 남의 알림이면 빈 값
    Optional<Notification> findByIdAndUserId(Long id, Long userId);
}
