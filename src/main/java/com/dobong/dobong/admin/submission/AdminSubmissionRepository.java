package com.dobong.dobong.admin.submission;

import com.dobong.dobong.readinglog.ReadingLog;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface AdminSubmissionRepository extends Repository<ReadingLog, Long> {

    // 쿼리 결과 한 줄을 담는 그릇
    // - timestamptz는 native 쿼리에서 Instant로 옴. OffsetDateTime으로 받으면 값이 있을 때 500
    // - 화면용 한국 시간 변환은 서비스에서
    interface Row {
        Long getId();
        String getParticipantName();
        String getBookTitle();
        Integer getStartPage();
        Integer getEndPage();
        LocalDate getReadDate();
        String getStatus();
        Instant getSubmittedAt();
        String getReview();
        Integer getReviewLength();
    }

    // 기록 한 건 상세를 담는 그릇
    interface DetailRow {
        Long getId();
        Long getEnrollmentId();
        String getParticipantName();
        String getBookTitle();
        String getAuthor();
        Integer getStartPage();
        Integer getEndPage();
        LocalDate getReadDate();
        String getStatus();
        String getQuote();
        String getReview();
        Integer getReviewLength();
        String getLibrarianComment();
        Instant getSubmittedAt();
        Instant getReviewedAt();
    }

    // 회차 조건 (F-0806). roundId가 null이면 전체 회차
    // - null Long을 그대로 넘기면 Hibernate가 타입을 몰라 bytea로 보내고, PostgreSQL이 bigint로 바꾸지 못해 500
    // - 그래서 "전체 여부"(boolean)와 항상 값이 있는 회차 id(long)로 나눠 넘김
    default List<Row> search(String status, String keywordPattern, Long roundId) {
        return searchRows(status, keywordPattern, roundId == null, roundId == null ? 0L : roundId);
    }

    default long countPending(Long roundId) {
        return countPendingRows(roundId == null, roundId == null ? 0L : roundId);
    }

    // 상태/검색어는 "값이 있으면 적용, 없으면 무시"
    @Query(value = """
            SELECT rl.id           AS "id",
                   u.name          AS "participantName",
                   b.title         AS "bookTitle",
                   rl.start_page   AS "startPage",
                   rl.end_page     AS "endPage",
                   rl.read_date    AS "readDate",
                   rl.status       AS "status",
                   rl.submitted_at AS "submittedAt",
                   rl.review       AS "review",
                   COALESCE(char_length(rl.review), 0) AS "reviewLength"
            FROM reading_logs rl
            JOIN enrollment_books eb ON eb.id = rl.enrollment_book_id
            JOIN enrollments e       ON e.id = eb.enrollment_id
            JOIN users u             ON u.id = e.user_id
            JOIN books b             ON b.id = eb.book_id
            WHERE rl.status NOT IN ('DRAFT', 'SAVED') -- 작성중, 저장(심사 안 함)은 접수함에 넣지 않는다
              AND (CAST(:status AS varchar) IS NULL OR rl.status = CAST(:status AS varchar))
              AND (CAST(:keyword AS varchar) IS NULL
                   OR u.name LIKE CAST(:keyword AS varchar)
                   OR b.title LIKE CAST(:keyword AS varchar))
              AND (:allRounds OR e.round_id = :roundId)
            ORDER BY rl.submitted_at DESC NULLS LAST, rl.id DESC
            """, nativeQuery = true)
    List<Row> searchRows(@Param("status") String status,
                         @Param("keyword") String keywordPattern,
                         @Param("allRounds") boolean allRounds,
                         @Param("roundId") long roundId);

    // 기록 한 건 상세. 접수함과 같은 기준으로 작성중, 저장 기록은 돌려주지 않는다
    @Query(value = """
            SELECT rl.id                AS "id",
                   e.id                 AS "enrollmentId",
                   u.name               AS "participantName",
                   b.title              AS "bookTitle",
                   b.author             AS "author",
                   rl.start_page        AS "startPage",
                   rl.end_page          AS "endPage",
                   rl.read_date         AS "readDate",
                   rl.status            AS "status",
                   rl.quote             AS "quote",
                   rl.review            AS "review",
                   COALESCE(char_length(rl.review), 0) AS "reviewLength",
                   rl.librarian_comment AS "librarianComment",
                   rl.submitted_at      AS "submittedAt",
                   rl.reviewed_at       AS "reviewedAt"
            FROM reading_logs rl
            JOIN enrollment_books eb ON eb.id = rl.enrollment_book_id
            JOIN enrollments e       ON e.id = eb.enrollment_id
            JOIN users u             ON u.id = e.user_id
            JOIN books b             ON b.id = eb.book_id
            WHERE rl.id = :id
              AND rl.status NOT IN ('DRAFT', 'SAVED')
            """, nativeQuery = true)
    Optional<DetailRow> findDetail(@Param("id") Long id);

    // 심사 대기 건수. allRounds가 false면 그 회차만 (F-0806)
    @Query(value = """
            SELECT COUNT(*)
            FROM reading_logs rl
            JOIN enrollment_books eb ON eb.id = rl.enrollment_book_id
            JOIN enrollments e       ON e.id = eb.enrollment_id
            WHERE rl.status = 'SUBMITTED'
              AND (:allRounds OR e.round_id = :roundId)
            """, nativeQuery = true)
    long countPendingRows(@Param("allRounds") boolean allRounds, @Param("roundId") long roundId);

    // [02 추가] 승인: 심사 대기(SUBMITTED)인 건만 가능
    @Modifying
    @Query(value = """
            UPDATE reading_logs
               SET status = 'APPROVED', reviewed_by = :adminId, reviewed_at = now(),
                   librarian_comment = NULL, updated_at = now()
             WHERE id = :id AND status = 'SUBMITTED'
            """, nativeQuery = true)
    int approve(@Param("id") Long id, @Param("adminId") Long adminId);

    // [02 추가] 보완요청: 심사 대기인 건만 가능, 사유 저장
    @Modifying
    @Query(value = """
            UPDATE reading_logs
               SET status = 'REVISION_REQUESTED', reviewed_by = :adminId, reviewed_at = now(),
                   librarian_comment = :comment, updated_at = now()
             WHERE id = :id AND status = 'SUBMITTED'
            """, nativeQuery = true)
    int requestRevision(@Param("id") Long id, @Param("adminId") Long adminId,
                        @Param("comment") String comment);

    // [02 추가] 승인 취소: 승인된 건만 가능, 심사 대기로 되돌림
    @Modifying
    @Query(value = """
            UPDATE reading_logs
               SET status = 'SUBMITTED', reviewed_by = NULL, reviewed_at = NULL,
                   updated_at = now()
             WHERE id = :id AND status = 'APPROVED'
            """, nativeQuery = true)
    int cancelApproval(@Param("id") Long id);

    // [02 추가] 0건 갱신됐을 때 "없는 기록"인지 "상태가 안 맞는 기록"인지 구분용
    @Query(value = "SELECT status FROM reading_logs WHERE id = :id", nativeQuery = true)
    Optional<String> findStatus(@Param("id") Long id);

    // 알림 받을 참가자 찾기: 독서기록 → 등록 도서 → 참가 신청 → 회원 (F-0407)
    @Query(value = """
            SELECT e.user_id
              FROM reading_logs rl
              JOIN enrollment_books eb ON eb.id = rl.enrollment_book_id
              JOIN enrollments e       ON e.id = eb.enrollment_id
             WHERE rl.id = :id
            """, nativeQuery = true)
    Optional<Long> findUserIdByReadingLogId(@Param("id") Long id);
}