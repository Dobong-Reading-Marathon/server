package com.dobong.dobong.admin;

import com.dobong.dobong.admin.dto.UserWithdrawalRequest;
import com.dobong.dobong.user.UserWithdrawalService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 관리자 대리 회원 탈퇴 (이슈 10). 서면·전화 등으로 삭제를 요구받은 경우
 */
@RestController
@RequiredArgsConstructor
public class UserWithdrawalController {

	private final UserWithdrawalService userWithdrawalService;

	@PostMapping("/api/admin/user-withdrawals")
	public ResponseEntity<Void> withdraw(@AuthenticationPrincipal AdminPrincipal admin,
			@Valid @RequestBody UserWithdrawalRequest request) {
		userWithdrawalService.withdrawByAdmin(admin.adminId(), request.name(), request.phone());
		return ResponseEntity.noContent().build();
	}
}
