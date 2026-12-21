package com.dobong.dobong.round.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 코스 수정 요청 (F-0806). 모든 칸을 보냄 (빠진 값으로 바뀌는 사고 방지)
 *
 * @param family      가족 코스 여부. 신청자가 있으면 바꿀 수 없음
 * @param targetPages 완주 쪽수. 0이면 쪽수 기준 없음
 * @param sortOrder   화면 순서 (작은 값이 먼저)
 */
public record CourseUpdateRequest(
		@NotBlank(message = "코스 이름을 입력해 주세요.")
		@Size(max = 50, message = "코스 이름은 50자 이하로 입력해 주세요.")
		@Pattern(regexp = "^[^\\p{Cntrl}<>]*$", message = "코스 이름에 사용할 수 없는 문자가 있습니다.")
		String name,

		@NotNull(message = "가족 코스 여부를 보내 주세요.")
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
		Integer targetReviews,

		@NotNull(message = "순서를 입력해 주세요.")
		@Min(value = 0, message = "순서는 0 이상입니다.")
		@Max(value = 999, message = "순서는 999 이하입니다.")
		Integer sortOrder
) {
}
