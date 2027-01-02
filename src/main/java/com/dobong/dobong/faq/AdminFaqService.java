package com.dobong.dobong.faq;

import com.dobong.dobong.common.ApiException;
import com.dobong.dobong.faq.dto.FaqCreateRequest;
import com.dobong.dobong.faq.dto.FaqCreateResponse;
import com.dobong.dobong.faq.dto.FaqResponse;
import com.dobong.dobong.faq.dto.FaqUpdateRequest;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * FAQ 게시판의 자주 묻는 질문 (관리자).
 */
@Service
@RequiredArgsConstructor
public class AdminFaqService {

    private final FaqRepository faqRepository;

    // 자주 묻는 질문 목록 (최신순)
    @Transactional(readOnly = true)
    public List<FaqResponse> getFaqs() {
        return faqRepository.findAllByOrderByIdDesc().stream()
                .map(FaqResponse::of)
                .toList();
    }

    // 자주 묻는 질문 등록
    @Transactional
    public FaqCreateResponse create(FaqCreateRequest request) {
        Faq faq = faqRepository.save(
                Faq.of(request.category(), request.question(), request.answer())
        );
        return new FaqCreateResponse(faq.getId());
    }

    // 자주 묻는 질문 수정
    @Transactional
    public void update(Long id, FaqUpdateRequest request) {
        findFaq(id).update(request.category(), request.question(), request.answer());
    }

    // 자주 묻는 질문 삭제
    @Transactional
    public void delete(Long id) {
        faqRepository.delete(findFaq(id));
    }

    // FAQ 찾기 (없으면 404)
    private Faq findFaq(Long id) {
        return faqRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("FAQ_NOT_FOUND", "자주 묻는 질문을 찾을 수 없습니다."));
    }
}