package com.dobong.dobong.admin;

import com.dobong.dobong.admin.dto.AdminAccountCreateRequest;
import com.dobong.dobong.admin.dto.AdminAccountResponse;
import com.dobong.dobong.admin.dto.AdminTemporaryPasswordResponse;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 관리자 계정 관리 API. 최고 관리자만 (SecurityConfig: /api/admin/accounts/** → ROLE_SUPER_ADMIN)
 *
 * 임시 비밀번호가 담긴 응답은 브라우저·프록시가 저장하지 않게 no-store
 */
@RestController
@RequiredArgsConstructor
public class AdminAccountController {

	private final AdminAccountService adminAccountService;

	@GetMapping("/api/admin/accounts")
	public List<AdminAccountResponse> list() {
		return adminAccountService.list();
	}

	@PostMapping("/api/admin/accounts")
	public ResponseEntity<AdminTemporaryPasswordResponse> create(@AuthenticationPrincipal AdminPrincipal admin,
			@Valid @RequestBody AdminAccountCreateRequest request) {
		AdminTemporaryPasswordResponse response = adminAccountService.create(admin.adminId(), request.loginId(),
				request.name(), request.role());
		return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore()).body(response);
	}

	@PostMapping("/api/admin/accounts/{id}/disable")
	public ResponseEntity<Void> disable(@AuthenticationPrincipal AdminPrincipal admin, @PathVariable Long id) {
		adminAccountService.disable(admin.adminId(), id);
		return ResponseEntity.noContent().build();
	}

	@PostMapping("/api/admin/accounts/{id}/enable")
	public ResponseEntity<Void> enable(@AuthenticationPrincipal AdminPrincipal admin, @PathVariable Long id) {
		adminAccountService.enable(admin.adminId(), id);
		return ResponseEntity.noContent().build();
	}

	@PostMapping("/api/admin/accounts/{id}/password-reset")
	public ResponseEntity<AdminTemporaryPasswordResponse> resetPassword(@AuthenticationPrincipal AdminPrincipal admin,
			@PathVariable Long id) {
		AdminTemporaryPasswordResponse response = adminAccountService.resetPassword(admin.adminId(), id);
		return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(response);
	}
}
