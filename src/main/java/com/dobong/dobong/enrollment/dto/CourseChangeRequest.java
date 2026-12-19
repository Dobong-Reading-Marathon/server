package com.dobong.dobong.enrollment.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * 코스 변경 요청 (F-0202). 같은 회차의 코스만
 */
public record CourseChangeRequest(
		@NotNull(message = "코스를 선택해 주세요.")
		@Positive(message = "코스를 선택해 주세요.")
		Long courseId) {
}
