package com.dobong.dobong.notice;

import org.springframework.data.jpa.repository.JpaRepository;

// 공지사항 저장 후 찾기

public interface NoticeRepository extends JpaRepository<Notice, Long> {
    
}