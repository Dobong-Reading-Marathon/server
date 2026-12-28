package com.dobong.dobong.inquiry;

import com.dobong.dobong.common.ApiException;
import com.dobong.dobong.inquiry.InquiryRepository.InquiryWithUserName;
import com.dobong.dobong.inquiry.dto.AdminInquiryResponse;
import com.dobong.dobong.inquiry.dto.InquiryAnswerRequest;
import com.dobong.dobong.notification.NotificationService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * FAQ 게시판의 직접 질의응답 (관리자).
 */
@Service
@RequiredArgsConstructor
public class AdminInquiryService {

    private final InquiryRepository inquiryRepository;
    private final NotificationService notificationService;

    // 들어온 질문 목록. 최신순. answered가 null이면 전체
    @Transactional(readOnly = true)
    public List<AdminInquiryResponse> getInquiries(Boolean answered) {
        List<InquiryWithUserName> rows = answered == null
                ? inquiryRepository.findAllWithUserName()
                : inquiryRepository.findAllWithUserNameByAnswered(answered);

        return rows.stream()
                .map(row -> AdminInquiryResponse.of(row.getInquiry(), row.getUserName()))
                .toList();
    }

    // 답변 달기. 이미 답변한 질문이면 새 답변으로 바뀐다
    // 알림은 첫 답변 때만 질문한 참가자에게 보낸다
    @Transactional
    public void answer(Long inquiryId, Long adminId, InquiryAnswerRequest request) {
        Inquiry inquiry = inquiryRepository.findById(inquiryId)
                .orElseThrow(() -> ApiException.notFound("INQUIRY_NOT_FOUND", "질문을 찾을 수 없습니다."));

        // 답변을 저장하면 answeredAt이 채워지므로, 첫 답변인지 먼저 확인해 둔다
        boolean firstAnswer = inquiry.getAnsweredAt() == null;

        inquiry.answer(request.answer(), adminId);

        if (firstAnswer) {
            notificationService.createInquiryAnswered(inquiry.getUserId(), inquiry.getId());
        }
    }
}