package com.dobong.dobong.notice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// 공지사항 수정 요청 ( 관리자 ) 
public record NoticeUpdateRequest(

    // 수정한 제목(빈칸 있으면 안되고,최대 200자)
    @NotBlank(message="제목을 입력해 주세요")
    @Size(max=200,message="제목은 최대 200자까지 입력 가능합니다.")
    String title,

    // 수정한 내용 (빈칸 있으면 안됨)
    @NotBlank(message="내용을 입력해 주세요")
    String content
    
){}