package com.dobong.dobong.notice;

import com.dobong.dobong.common.ApiException;
import com.dobong.dobong.notice.dto.NoticeDetailResponse;
import com.dobong.dobong.notice.dto.NoticeListResponse;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// 참가자가 공지사항을 볼 때 사용하는 서비스
@Service
@RequiredArgsConstructor
public class NoticeService {

    private final NoticeRepository noticeRepository;

    // 공지사항 목록 (최신순)
    @Transactional(readOnly = true)
    public List<NoticeListResponse> getNotices() {
        return noticeRepository.findAllByOrderByIdDesc().stream()
                .map(NoticeListResponse::of)
                .toList();
    }

    // 공지사항 상세
    @Transactional(readOnly = true)
    public NoticeDetailResponse getNotice(Long id) {
        return noticeRepository.findById(id)
                .map(NoticeDetailResponse::of)
                .orElseThrow(() -> ApiException.notFound("NOTICE_NOT_FOUND", "공지사항을 찾을 수 없습니다."));
    }
}