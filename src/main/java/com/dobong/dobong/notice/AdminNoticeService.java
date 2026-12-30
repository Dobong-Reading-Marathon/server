package com.dobong.dobong.notice;

import com.dobong.dobong.common.ApiException;
import com.dobong.dobong.notice.dto.NoticeCreateRequest;
import com.dobong.dobong.notice.dto.NoticeCreateResponse;
import com.dobong.dobong.notice.dto.NoticeUpdateRequest;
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

    // 공지사항 수정 (없는 공지면 404)
    @Transactional
    public void update(Long id, NoticeUpdateRequest request) {
        Notice notice = noticeRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("NOTICE_NOT_FOUND", "공지사항을 찾을 수 없습니다."));
        notice.update(request.title(), request.content());
    }

    // 공지사항 삭제 
    @Transactional
    public void delete(Long id){
        noticeRepository.delete(findNotice(id));
    }

    // 공지 찾기
    private Notice findNotice(Long id){
        return noticeRepository.findById(id)
            .orElseThrow(()->ApiException.notFound("NOTICE_NOT_FOUND", "공지사항을 찾을 수 없습니다."));
    }
}