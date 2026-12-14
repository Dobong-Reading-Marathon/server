package com.dobong.dobong.admin;

import com.dobong.dobong.admin.dto.PasswordResetRequest;
import com.dobong.dobong.admin.dto.PasswordResetResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class PasswordResetController {

	private final PasswordResetService passwordResetService;

	// [F-0105] 관리자 비밀번호 초기화. 관리자 토큰 필요 (/api/admin/**)
	// 응답에 임시 비밀번호가 있어 브라우저·프록시가 저장하지 않게 no-store
	@PostMapping("/api/admin/password-resets")
	public ResponseEntity<PasswordResetResponse> reset(@AuthenticationPrincipal AdminPrincipal admin,
			@Valid @RequestBody PasswordResetRequest request) {
		PasswordResetResponse response = passwordResetService.reset(admin.adminId(), request.name(), request.phone(),
				request.temporaryPassword());
		return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(response);
	}
}
