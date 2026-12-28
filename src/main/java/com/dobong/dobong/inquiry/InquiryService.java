package com.dobong.dobong.inquiry;

import com.dobong.dobong.inquiry.dto.InquiryCreateRequest;
import com.dobong.dobong.inquiry.dto.InquiryCreateResponse;
import com.dobong.dobong.inquiry.dto.MyInquiryResponse;
import java.util.ArrayList;
import java.util.List;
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

    // 로그인한 참가자의 질문 목록. 최신순
    @Transactional(readOnly = true)
    public List<MyInquiryResponse> getMyInquiries(Long userId) {
        List<Inquiry> inquiries = inquiryRepository.findByUserIdOrderByIdDesc(userId);

        // 최신 질문이 맨 앞이라 번호는 전체 개수부터 1까지 줄어든다
        List<MyInquiryResponse> responses = new ArrayList<>();
        int myNo = inquiries.size();
        for (Inquiry inquiry : inquiries) {
            responses.add(MyInquiryResponse.of(inquiry, myNo));
            myNo--;
        }
        return responses;
    }
}