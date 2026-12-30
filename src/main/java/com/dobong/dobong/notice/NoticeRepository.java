package com.dobong.dobong.notice;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

// 공지사항 조회 및 저장
public interface NoticeRepository extends JpaRepository<Notice, Long> {

    // 전체 공지를 최신순으로 찾기
    List<Notice> findAllByOrderByIdDesc();
}