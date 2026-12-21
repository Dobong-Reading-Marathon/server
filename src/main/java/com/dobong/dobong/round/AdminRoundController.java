package com.dobong.dobong.round;

import com.dobong.dobong.admin.AdminPrincipal;
import com.dobong.dobong.round.dto.AdminCourseItem;
import com.dobong.dobong.round.dto.AdminRoundDetail;
import com.dobong.dobong.round.dto.AdminRoundItem;
import com.dobong.dobong.round.dto.CourseCreateRequest;
import com.dobong.dobong.round.dto.CourseUpdateRequest;
import com.dobong.dobong.round.dto.RoundCreateRequest;
import com.dobong.dobong.round.dto.RoundPeriodRequest;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * [F-0806] 회차 관리 API. /api/admin/** 라 관리자만 (SecurityConfig)
 */
@RestController
@RequiredArgsConstructor
public class AdminRoundController {

	private final AdminRoundService adminRoundService;

	// 회차 선택 목록
	@GetMapping("/api/admin/rounds")
	public List<AdminRoundItem> list() {
		return adminRoundService.list();
	}

	// 회차 1개와 코스 (코스별 참가 수 포함)
	@GetMapping("/api/admin/rounds/{roundId}")
	public AdminRoundDetail detail(@PathVariable Long roundId) {
		return adminRoundService.detail(roundId);
	}

	// 새 회차 저장
	@PostMapping("/api/admin/rounds")
	public ResponseEntity<AdminRoundDetail> create(@AuthenticationPrincipal AdminPrincipal admin,
			@Valid @RequestBody RoundCreateRequest request) {
		return ResponseEntity.status(HttpStatus.CREATED).body(adminRoundService.create(admin.adminId(), request));
	}

	// 회차 기간 수정
	@PutMapping("/api/admin/rounds/{roundId}")
	public AdminRoundDetail updatePeriod(@AuthenticationPrincipal AdminPrincipal admin, @PathVariable Long roundId,
			@Valid @RequestBody RoundPeriodRequest request) {
		return adminRoundService.updatePeriod(admin.adminId(), roundId, request);
	}

	// 코스 추가
	@PostMapping("/api/admin/rounds/{roundId}/courses")
	public ResponseEntity<AdminCourseItem> addCourse(@AuthenticationPrincipal AdminPrincipal admin,
			@PathVariable Long roundId, @Valid @RequestBody CourseCreateRequest request) {
		return ResponseEntity.status(HttpStatus.CREATED)
				.body(adminRoundService.addCourse(admin.adminId(), roundId, request));
	}

	// 코스 수정
	@PutMapping("/api/admin/courses/{courseId}")
	public AdminCourseItem updateCourse(@AuthenticationPrincipal AdminPrincipal admin, @PathVariable Long courseId,
			@Valid @RequestBody CourseUpdateRequest request) {
		return adminRoundService.updateCourse(admin.adminId(), courseId, request);
	}

	// 코스 삭제
	@DeleteMapping("/api/admin/courses/{courseId}")
	public ResponseEntity<Void> deleteCourse(@AuthenticationPrincipal AdminPrincipal admin,
			@PathVariable Long courseId) {
		adminRoundService.deleteCourse(admin.adminId(), courseId);
		return ResponseEntity.noContent().build();
	}
}
