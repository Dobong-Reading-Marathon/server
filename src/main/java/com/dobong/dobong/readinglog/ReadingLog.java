package com.dobong.dobong.readinglog;

import com.dobong.dobong.book.EnrollmentBook;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import java.time.LocalDate;
import java.time.OffsetDateTime;

/**
 * 독서기록 (reading_logs). 내서재 도서 한 권에 읽은 쪽 범위(시작~끝 쪽, 읽은 날짜)를 기록한다.
 * 한 도서에 여러 기록 가능, 글귀·서평은 선택. 생성 시 상태는 SAVED(저장). (F-0401)
 */

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "reading_logs")

public class ReadingLog {

    //기록 번호
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 기록 대상 내 서재 도서(기록 여러개 : 도서 1개, 필요할 때만 조회)
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "enrollment_book_id")
    private EnrollmentBook enrollmentBook;

    // 시작 쪽수
    @Column(nullable = false)
    private Integer startPage;

    // 끝 쪽수
    @Column(nullable = false)
    private Integer endPage;

    // 읽은 날짜
    @Column(nullable = false)
    private LocalDate readDate;

    // 마음에 드는 글귀
    @Column(columnDefinition = "TEXT")
    private String quote;

    // 서평
    @Column(columnDefinition = "TEXT")
    private String review;

    // 기록 상태 : 문자열로 저장
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ReadingLogStatus status;

    // 제출 일시
    @Column
    private OffsetDateTime submittedAt;

    // 사서 코멘트
    @Column(columnDefinition = "TEXT")
    private String librarianComment;

    // 심사 시각
    @Column
    private OffsetDateTime reviewedAt;

    // 심사를 받을 수 있는 서평 글자 수. 이보다 짧은 서평은 서평 편수에 들어가지 않는다.
    public static final int MIN_REVIEW_LENGTH = 500;

    // 기록 상태
    // 저장 -> 제출(서평 500자 이상만): SUBMITTED(심사) -> APPROVED / REVISION_REQUESTED
    // 작성중(DRAFT)은 V20에서 저장으로 합쳤다. 제출하지 않은 기록은 모두 SAVED다
    public enum ReadingLogStatus {
        SUBMITTED,           // 제출 (심사 대기)
        APPROVED,            // 승인
        REVISION_REQUESTED,  // 보완요청
        SAVED                // 저장 (제출 전. 쪽수에 반영되고 고치거나 지울 수 있음)
    }

    public ReadingLog(EnrollmentBook enrollmentBook, Integer startPage,Integer endPage,
                      LocalDate readDate,String quote,String review){
        this.enrollmentBook = enrollmentBook;
        this.startPage= startPage;
        this.endPage = endPage;
        this.readDate = readDate;
        this.quote = quote;
        this.review = review;

        this.status = ReadingLogStatus.SAVED;
    }

    // 서평 수정
    public void updateReview(String review){
        this.review=review;
    }

    // 기록 수정
    public void updateLog(Integer startPage, Integer endPage, LocalDate readDate,
                          String quote, String review){
        this.startPage = startPage;
        this.endPage = endPage;
        this.readDate = readDate;
        this.quote = quote;
        this.review = review;
    }

    // 기록을 수정할 수 있는 상태 (저장, 보완요청)
    // 보완요청 기록은 고쳐도 상태가 그대로다. 사서 코멘트가 남는다
    public boolean isEditable(){
        return status == ReadingLogStatus.SAVED
                || status == ReadingLogStatus.REVISION_REQUESTED;
    }

    // 기록을 삭제할 수 있는 상태 (저장만)
    // 제출한 기록(심사 대기, 승인, 보완요청)은 심사 이력이 남도록 지우지 않는다.
    public boolean isDeletable(){
        return status == ReadingLogStatus.SAVED;
    }

    // 제출할 수 있는 상태인가 (저장, 보완요청). 서평 길이는 따로 본다 (hasReviewForApproval)
    public boolean isSubmittable(){
        return isEditable();
    }

    // 서평이 심사를 받을 만큼 긴가 (글자 수는 코드 포인트로 센다. DB의 char_length와 같은 기준)
    public boolean hasReviewForApproval(){
        return review != null && review.codePointCount(0, review.length()) >= MIN_REVIEW_LENGTH;
    }

    // 제출 처리: 심사 대기로 바꾼다. 서평 500자 이상인지는 서비스가 먼저 확인한다
    public void submit(OffsetDateTime submittedAt){
        this.status = ReadingLogStatus.SUBMITTED;
        this.submittedAt = submittedAt;
    }

}
