package com.dobong.dobong.round.dto;

import com.dobong.dobong.round.Course;

/**
 * 관리자 화면의 코스 한 줄 (F-0806)
 *
 * @param sortOrder       화면 순서 (작은 값이 먼저)
 * @param enrollmentCount 이 코스 참가 신청 수. 0이 아니면 삭제 불가, 기준을 바꾸면 이 참가자들의 진도가 바뀜
 */
public record AdminCourseItem(Long id, String name, boolean family, int targetPages, int targetBooks,
		int targetReviews, double distanceKm, int sortOrder, long enrollmentCount) {

	public static AdminCourseItem from(Course c, long enrollmentCount) {
		return new AdminCourseItem(c.getId(), c.getName(), c.isFamily(), c.getTargetPages(), c.getTargetBooks(),
				c.getTargetReviews(), c.distanceKm(), c.getSortOrder(), enrollmentCount);
	}
}
