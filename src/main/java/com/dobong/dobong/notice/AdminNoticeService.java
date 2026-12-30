package com.dobong.dobong.notice;

import com.dobong.dobong.notice.dto.NoticeCreateRequest;
import com.dobong.dobong.notice.dto.NoticeCreateResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// 공지사항 (관리자)
@Service
@RequiredArgsConstructor
public class AdminNoticeService {

    private final NoticeRepository noticeRepository;

    // 공지사항 등록
    @Transactional
    public NoticeCreateResponse create(NoticeCreateRequest request) {
        Notice notice = noticeRepository.save(
                Notice.of(request.title(), request.content())
        );
        return new NoticeCreateResponse(notice.getId());
    }
}