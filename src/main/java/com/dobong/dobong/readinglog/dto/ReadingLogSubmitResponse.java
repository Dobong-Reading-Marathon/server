package com.dobong.dobong.readinglog.dto;

import java.util.List;

/**
 * 독서기록 일괄 제출 응답 (F-0405).
 * 서평이 500자 이상인 기록만 받으며, 받은 기록은 모두 심사 대기(SUBMITTED)가 된다.
 */

public record ReadingLogSubmitResponse(
        // 심사 대기로 간 기록 번호 목록
        List<Long> submittedIds
) {}
