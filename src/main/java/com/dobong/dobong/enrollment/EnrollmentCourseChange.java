package com.dobong.dobong.enrollment;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 코스 변경 이력 한 줄 (enrollment_course_changes, V16, F-0202)
 */
@Entity
@Table(name = "enrollment_course_changes")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class EnrollmentCourseChange {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "enrollment_id", nullable = false, updatable = false)
	private Long enrollmentId;

	@Column(name = "from_course_id", nullable = false, updatable = false)
	private Long fromCourseId;

	@Column(name = "to_course_id", nullable = false, updatable = false)
	private Long toCourseId;

	@Column(name = "changed_at", nullable = false, updatable = false)
	private Instant changedAt;

	public static EnrollmentCourseChange of(Long enrollmentId, Long fromCourseId, Long toCourseId, Instant now) {
		EnrollmentCourseChange c = new EnrollmentCourseChange();
		c.enrollmentId = enrollmentId;
		c.fromCourseId = fromCourseId;
		c.toCourseId = toCourseId;
		c.changedAt = now;
		return c;
	}
}
