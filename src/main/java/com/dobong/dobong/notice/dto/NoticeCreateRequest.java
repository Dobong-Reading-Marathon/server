package com.dobong.dobong.notice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// 공지사항 등록 요청 (관리자)
public record NoticeCreateRequest(
        // 제목. 빈칸만 있으면 안 되고 200자까지
        @NotBlank(message = "제목을 입력해 주세요.")
        @Size(max = 200, message = "제목은 200자까지 입력할 수 있습니다.")
        String title,

        // 내용. 빈칸만 있으면 안 됨
        @NotBlank(message = "내용을 입력해 주세요.")
        String content
) {
}