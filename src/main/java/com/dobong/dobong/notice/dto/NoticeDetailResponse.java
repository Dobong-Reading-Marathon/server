package com.dobong.dobong.notice.dto;

import com.dobong.dobong.notice.Notice;
import java.time.Instant;

// 공지사항 상세 화면에 보이는 공지 한 건
public record NoticeDetailResponse(

        // 공지사항 id
        Long id,

        // 제목
        String title,

        // 내용
        String content,

        // 작성한 시각
        Instant createdAt,

        // 마지막으로 수정한 시각
        Instant updatedAt
) {

    // 엔티티를 응답 모양으로 바꾸기
    public static NoticeDetailResponse of(Notice notice) {
        return new NoticeDetailResponse(
                notice.getId(),
                notice.getTitle(),
                notice.getContent(),
                notice.getCreatedAt(),
                notice.getUpdatedAt()
        );
    }
}