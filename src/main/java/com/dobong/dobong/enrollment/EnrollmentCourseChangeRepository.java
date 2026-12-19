package com.dobong.dobong.enrollment;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EnrollmentCourseChangeRepository extends JpaRepository<EnrollmentCourseChange, Long> {

	List<EnrollmentCourseChange> findByEnrollmentIdOrderByIdAsc(Long enrollmentId);
}
