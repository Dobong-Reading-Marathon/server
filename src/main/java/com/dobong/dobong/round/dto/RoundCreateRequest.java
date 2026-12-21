package com.dobong.dobong.round.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;

/**
 * 새 회차 만들기 요청 (F-0806). 회차와 코스 기준을 한 번에 저장
 * - 날짜 사이 규칙과 코스 이름 중복은 서비스에서 검사
 *
 * @param year    "2027 회차"의 2027. 회차 번호는 서버가 1로 저장
 * @param courses 화면의 코스 줄 순서대로. 이 순서가 참가자 화면의 코스 순서
 * @param awardText 시상 안내 글 (F-0204, 선택). 직전 회차 글로 미리 채워 보냄
 */
public record RoundCreateRequest(
		@NotNull(message = "회차(연도)를 입력해 주세요.")
		@Min(value = 2000, message = "연도를 확인해 주세요.")
		@Max(value = 2100, message = "연도를 확인해 주세요.")
		Integer year,

		@NotNull(message = "운영 시작일을 입력해 주세요.")
		LocalDate startDate,

		@NotNull(message = "운영 종료일을 입력해 주세요.")
		LocalDate endDate,

		@NotNull(message = "신청 시작일을 입력해 주세요.")
		LocalDate applyStart,

		@NotNull(message = "신청 마감일을 입력해 주세요.")
		LocalDate applyEnd,

		@NotEmpty(message = "코스를 1개 이상 입력해 주세요.")
		@Size(max = 20, message = "코스는 20개까지 만들 수 있습니다.")
		List<@NotNull(message = "코스 정보를 입력해 주세요.") @Valid CourseCreateRequest> courses,

		@Size(max = 1000, message = "시상 안내는 1,000자 이하로 입력해 주세요.")
		@Pattern(regexp = AwardText.ALLOWED, message = "시상 안내에 사용할 수 없는 문자가 있습니다.")
		String awardText
) {
}
