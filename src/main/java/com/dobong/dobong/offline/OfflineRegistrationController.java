package com.dobong.dobong.offline;

import com.dobong.dobong.admin.AdminPrincipal;
import com.dobong.dobong.offline.dto.ExistingMemberEnrollRequest;
import com.dobong.dobong.offline.dto.OfflineEnrollmentResponse;
import com.dobong.dobong.offline.dto.OfflineRegistrationRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * [F-0805] 오프라인 접수자 등록. 관리자만 (SecurityConfig의 /api/admin/** 규칙)
 */
@RestController
@RequiredArgsConstructor
public class OfflineRegistrationController {

	private final OfflineRegistrationService offlineRegistrationService;

	// 방문 신청서로 새 회원 등록 + 참가 신청
	@PostMapping("/api/admin/rounds/{roundId}/offline-registrations")
	@ResponseStatus(HttpStatus.CREATED)
	public OfflineEnrollmentResponse register(@AuthenticationPrincipal AdminPrincipal admin,
			@PathVariable long roundId, @Valid @RequestBody OfflineRegistrationRequest request) {
		return offlineRegistrationService.register(admin.adminId(), roundId, request);
	}

	// 이미 가입한 회원을 방문 신청서로 참가 등록
	@PostMapping("/api/admin/rounds/{roundId}/enrollments")
	@ResponseStatus(HttpStatus.CREATED)
	public OfflineEnrollmentResponse enrollExisting(@AuthenticationPrincipal AdminPrincipal admin,
			@PathVariable long roundId, @Valid @RequestBody ExistingMemberEnrollRequest request) {
		return offlineRegistrationService.enrollExisting(admin.adminId(), roundId, request);
	}
}
