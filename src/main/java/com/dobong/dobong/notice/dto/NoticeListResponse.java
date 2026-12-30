package com.dobong.dobong.notice.dto;

import com.dobong.dobong.notice.Notice;
import java.time.Instant;

// 공지사항 목록에 보이는 공지 
public record NoticeListResponse(
    
    // 공지사항 ID
    Long id,

    // 제목 
    String title,

    // 작성한 시각
    Instant createdAt
){
    // 엔티티 -> 응답 모양으로 바꾸기
    public static NoticeListResponse of(Notice notice){
        return new NoticeListResponse(
            notice.getId(),
            notice.getTitle(),
            notice.getCreatedAt()
        );
    }
}