package com.dobong.dobong.admin.round;

import com.dobong.dobong.round.Course;
import com.dobong.dobong.round.Round;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;

/**
 * 관리자 회차·코스 관리 요청과 응답 (F-0806)
 */
public final class AdminRoundDtos {

	private AdminRoundDtos() {
	}

	/**
	 * 회차 추가·수정 요청. 수정은 모든 값을 다시 보냄 (PUT)
	 *
	 * @param applyStart 참가 신청 시작일. 비우면 운영 시작일 기준
	 * @param applyEnd   참가 신청 마감일. 비우면 운영 종료일 기준
	 */
	public record RoundRequest(
			@NotNull(message = "연도를 입력해 주세요.")
			@Min(value = 2000, message = "연도는 2000~9999로 입력해 주세요.")
			@Max(value = 9999, message = "연도는 2000~9999로 입력해 주세요.")
			Integer year,

			@NotNull(message = "회차 번호를 입력해 주세요.")
			@Min(value = 1, message = "회차 번호는 1~999로 입력해 주세요.")
			@Max(value = 999, message = "회차 번호는 1~999로 입력해 주세요.")
			Integer roundNo,

			@NotNull(message = "운영 시작일을 입력해 주세요.")
			LocalDate startDate,

			@NotNull(message = "운영 종료일을 입력해 주세요.")
			LocalDate endDate,

			LocalDate applyStart,

			LocalDate applyEnd
	) {
	}

	/**
	 * 코스 추가·수정 요청. 수정은 모든 값을 다시 보냄 (PUT)
	 *
	 * @param family    가족 코스 여부. 비우면 일반 코스(false)
	 * @param sortOrder 화면 순서 (작을수록 앞). 추가할 때 비우면 맨 뒤, 수정할 때 비우면 그대로
	 */
	public record CourseRequest(
			@NotBlank(message = "코스 이름을 입력해 주세요.")
			@Size(max = 50, message = "코스 이름은 50자 이하로 입력해 주세요.")
			String name,

			Boolean family,

			@NotNull(message = "완주 쪽수를 입력해 주세요.")
			@Min(value = 1, message = "완주 쪽수는 1 이상으로 입력해 주세요.")
			@Max(value = 1_000_000, message = "완주 쪽수는 1,000,000 이하로 입력해 주세요.")
			Integer targetPages,

			@NotNull(message = "완주 권수를 입력해 주세요.")
			@Min(value = 0, message = "완주 권수는 0 이상으로 입력해 주세요.")
			@Max(value = 10_000, message = "완주 권수는 10,000 이하로 입력해 주세요.")
			Integer targetBooks,

			@NotNull(message = "서평 편수를 입력해 주세요.")
			@Min(value = 0, message = "서평 편수는 0 이상으로 입력해 주세요.")
			@Max(value = 10_000, message = "서평 편수는 10,000 이하로 입력해 주세요.")
			Integer targetReviews,

			@Min(value = 0, message = "순서는 0 이상으로 입력해 주세요.")
			@Max(value = 10_000, message = "순서는 10,000 이하로 입력해 주세요.")
			Integer sortOrder
	) {
	}

	/**
	 * 회차 목록의 한 줄
	 *
	 * @param enrollmentCount 참가 신청 수. 0이면 삭제할 수 있음
	 */
	public record RoundSummary(Long id, int year, int roundNo, LocalDate startDate, LocalDate endDate,
			LocalDate applyStart, LocalDate applyEnd, long enrollmentCount) {

		static RoundSummary of(Round r, long enrollmentCount) {
			return new RoundSummary(r.getId(), r.getYear(), r.getRoundNo(), r.getStartDate(), r.getEndDate(),
					r.getApplyStart(), r.getApplyEnd(), enrollmentCount);
		}
	}

	/**
	 * 회차 상세 (코스와 완주 기준 포함)
	 *
	 * @param applyOpen 오늘(한국 날짜) 참가 신청을 받는지
	 * @param courses   코스 순서대로
	 */
	public record RoundDetail(Long id, int year, int roundNo, LocalDate startDate, LocalDate endDate,
			LocalDate applyStart, LocalDate applyEnd, boolean applyOpen, long enrollmentCount,
			List<CourseItem> courses) {
	}

	/**
	 * 코스와 완주 기준
	 *
	 * @param distanceKm      화면 표시용 거리 (완주 쪽수 ÷ 1,000)
	 * @param enrollmentCount 이 코스로 신청한 수. 0이어도 코스 변경 이력이 있으면 삭제할 수 없음
	 */
	public record CourseItem(Long id, Long roundId, String name, boolean family, int targetPages,
			int targetBooks, int targetReviews, int sortOrder, double distanceKm, long enrollmentCount) {

		static CourseItem of(Course c, Long roundId, long enrollmentCount) {
			return new CourseItem(c.getId(), roundId, c.getName(), c.isFamily(), c.getTargetPages(),
					c.getTargetBooks(), c.getTargetReviews(), c.getSortOrder(), c.distanceKm(), enrollmentCount);
		}
	}
}
