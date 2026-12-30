package com.dobong.dobong.notice;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 관리자가 등록한 공지사항 건 
@Entity
@Table(name = "notices")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Notice{

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 제목
    @Column(name="title",nullable = false,length = 200)
    private String title;

    //내용
    @Column(name="content",nullable = false)
    private String content;

    // 작성한 시각
    @Column(name="created_at",nullable = false,updatable = false)
    private Instant createdAt;

    // 마지막으로 수정한 시각
    @Column(name="updated_at",nullable = false)
    private Instant updatedAt;

    //공지사항을 만들 때 쓰느 메서드 
    public static Notice of(String title,String content){
        Instant now = Instant.now();
        Notice notice = new Notice();
        notice.title=title;
        notice.content=content;
        notice.createdAt=now;
        notice.updatedAt=now;
        return notice;
    }

    // 공지사항을 수정할때 쓰는 메서드
    public void update (String title,String content){
        this.title=title;
        this.content=content;
        this.updatedAt=Instant.now();
    }
}