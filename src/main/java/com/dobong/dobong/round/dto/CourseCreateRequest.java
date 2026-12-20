package com.dobong.dobong.round.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 새 회차의 코스 한 줄 (F-0806)
 *
 * @param family      가족 코스 여부 (보내지 않으면 false)
 * @param targetPages 완주 쪽수. 0이면 쪽수 기준 없음
 */
public record CourseCreateRequest(
		@NotBlank(message = "코스 이름을 입력해 주세요.")
		@Size(max = 50, message = "코스 이름은 50자 이하로 입력해 주세요.")
		@Pattern(regexp = "^[^\\p{Cntrl}<>]*$", message = "코스 이름에 사용할 수 없는 문자가 있습니다.")
		String name,

		Boolean family,

		@NotNull(message = "완주 쪽수를 입력해 주세요.")
		@Min(value = 0, message = "완주 쪽수는 0 이상입니다.")
		@Max(value = 1_000_000, message = "완주 쪽수가 너무 큽니다.")
		Integer targetPages,

		@NotNull(message = "완주 권수를 입력해 주세요.")
		@Min(value = 0, message = "완주 권수는 0 이상입니다.")
		@Max(value = 10_000, message = "완주 권수가 너무 큽니다.")
		Integer targetBooks,

		@NotNull(message = "서평 편수를 입력해 주세요.")
		@Min(value = 0, message = "서평 편수는 0 이상입니다.")
		@Max(value = 10_000, message = "서평 편수가 너무 큽니다.")
		Integer targetReviews
) {
}
