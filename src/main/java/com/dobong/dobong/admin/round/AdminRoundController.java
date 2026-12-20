package com.dobong.dobong.admin.round;

import com.dobong.dobong.admin.AdminPrincipal;
import com.dobong.dobong.admin.round.AdminRoundDtos.CourseItem;
import com.dobong.dobong.admin.round.AdminRoundDtos.CourseRequest;
import com.dobong.dobong.admin.round.AdminRoundDtos.RoundDetail;
import com.dobong.dobong.admin.round.AdminRoundDtos.RoundRequest;
import com.dobong.dobong.admin.round.AdminRoundDtos.RoundSummary;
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
 * [F-0806] 관리자 회차·코스 관리 API. 관리자만 (SecurityConfig의 /api/admin/** 규칙)
 *
 * 참가자 화면의 현재 회차 조회는 RoundController (GET /api/rounds/current)
 */
@RestController
@RequiredArgsConstructor
public class AdminRoundController {

	private final AdminRoundService service;

	@GetMapping("/api/admin/rounds")
	public List<RoundSummary> list() {
		return service.list();
	}

	@GetMapping("/api/admin/rounds/{roundId}")
	public RoundDetail detail(@PathVariable Long roundId) {
		return service.detail(roundId);
	}

	@PostMapping("/api/admin/rounds")
	public ResponseEntity<RoundDetail> createRound(@AuthenticationPrincipal AdminPrincipal admin,
			@Valid @RequestBody RoundRequest request) {
		return ResponseEntity.status(HttpStatus.CREATED).body(service.createRound(admin.adminId(), request));
	}

	@PutMapping("/api/admin/rounds/{roundId}")
	public RoundDetail updateRound(@AuthenticationPrincipal AdminPrincipal admin, @PathVariable Long roundId,
			@Valid @RequestBody RoundRequest request) {
		return service.updateRound(admin.adminId(), roundId, request);
	}

	@DeleteMapping("/api/admin/rounds/{roundId}")
	public ResponseEntity<Void> deleteRound(@AuthenticationPrincipal AdminPrincipal admin,
			@PathVariable Long roundId) {
		service.deleteRound(admin.adminId(), roundId);
		return ResponseEntity.noContent().build();
	}

	@PostMapping("/api/admin/rounds/{roundId}/courses")
	public ResponseEntity<CourseItem> createCourse(@AuthenticationPrincipal AdminPrincipal admin,
			@PathVariable Long roundId, @Valid @RequestBody CourseRequest request) {
		return ResponseEntity.status(HttpStatus.CREATED).body(service.createCourse(admin.adminId(), roundId, request));
	}

	@PutMapping("/api/admin/courses/{courseId}")
	public CourseItem updateCourse(@AuthenticationPrincipal AdminPrincipal admin, @PathVariable Long courseId,
			@Valid @RequestBody CourseRequest request) {
		return service.updateCourse(admin.adminId(), courseId, request);
	}

	@DeleteMapping("/api/admin/courses/{courseId}")
	public ResponseEntity<Void> deleteCourse(@AuthenticationPrincipal AdminPrincipal admin,
			@PathVariable Long courseId) {
		service.deleteCourse(admin.adminId(), courseId);
		return ResponseEntity.noContent().build();
	}
}
