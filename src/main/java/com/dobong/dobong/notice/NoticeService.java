package com.dobong.dobong.notice;

import com.dobong.dobong.notice.dto.NoticeListResponse;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// 참가자가 공지사항을 볼 때 사용하는 서비스 
@Service
@RequiredArgsConstructor
public class NoticeService{

    private final NoticeRepository noticeRepository;

    // 공지사항 목록 ( 최신순 ) 
    @Transactional(readOnly = true)
    public List<NoticeListResponse> getNotices(){
        return noticeRepository.findAllByOrderByIdDesc().stream()
            .map(NoticeListResponse::of)
            .toList();
    }
}