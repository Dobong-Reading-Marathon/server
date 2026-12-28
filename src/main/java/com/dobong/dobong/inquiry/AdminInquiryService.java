package com.dobong.dobong.inquiry;

import com.dobong.dobong.inquiry.InquiryRepository.InquiryWithUserName;
import com.dobong.dobong.inquiry.dto.AdminInquiryResponse;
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
}