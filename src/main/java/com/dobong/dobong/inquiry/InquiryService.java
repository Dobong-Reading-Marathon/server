package com.dobong.dobong.inquiry;

import com.dobong.dobong.inquiry.dto.InquiryCreateRequest;
import com.dobong.dobong.inquiry.dto.InquiryCreateResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * FAQ 게시판의 직접 질의응답.
 */
@Service
@RequiredArgsConstructor
public class InquiryService {

    private final InquiryRepository inquiryRepository;

    // 로그인한 참가자의 질문 저장
    @Transactional
    public InquiryCreateResponse create(Long userId, InquiryCreateRequest request) {
        Inquiry inquiry = inquiryRepository.save(
                Inquiry.of(userId, request.category(), request.question())
        );
        return new InquiryCreateResponse(inquiry.getId());
    }
}