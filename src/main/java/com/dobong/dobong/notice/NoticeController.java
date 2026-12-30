package com.dobong.dobong.notice;

import com.dobong.dobong.notice.dto.NoticeListResponse;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// 참가자가 공지사항을 볼 때 쓰는 API 
@RestController
@RequestMapping("/api/notices")
@RequiredArgsConstructor
public class NoticeController {

    private final NoticeService noticeService;

    // 공지사항 목록 보기(등록된 공지가 없으면 빈 목록)
    @GetMapping
    public List<NoticeListResponse> getNotices() {
        return noticeService.getNotices();
    }
}