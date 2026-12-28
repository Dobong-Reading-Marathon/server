package com.dobong.dobong.inquiry;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * 질문 조회·저장
 */
public interface InquiryRepository extends JpaRepository<Inquiry, Long> {

    // 한 사람의 질문을 최신순으로 찾기 (id가 클수록 나중에 한 질문)
    List<Inquiry> findByUserIdOrderByIdDesc(Long userId);

    // 모든 참가자의 질문을 이름과 함께 최신순으로 찾기 (관리자용)
    @Query("""
            select i as inquiry, u.name as userName
            from Inquiry i
            join User u on u.id = i.userId
            order by i.id desc
            """)
    List<InquiryWithUserName> findAllWithUserName();

    // 답변한 질문만(true) 또는 답변 안 된 질문만(false) 찾기 (관리자용)
    @Query("""
            select i as inquiry, u.name as userName
            from Inquiry i
            join User u on u.id = i.userId
            where (:answered = true and i.answeredAt is not null)
               or (:answered = false and i.answeredAt is null)
            order by i.id desc
            """)
    List<InquiryWithUserName> findAllWithUserNameByAnswered(@Param("answered") boolean answered);

    // 질문과 참가자 이름을 함께 담는 틀
    interface InquiryWithUserName {
        Inquiry getInquiry();

        String getUserName();
    }
}