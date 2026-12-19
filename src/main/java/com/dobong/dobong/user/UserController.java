package com.dobong.dobong.user;

import com.dobong.dobong.auth.AuthPrincipal;
import com.dobong.dobong.common.ApiException;
import com.dobong.dobong.user.dto.PasswordChangeRequest;
import com.dobong.dobong.user.dto.WithdrawalRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class UserController {

	private final UserRepository userRepository;
	private final PasswordChangeService passwordChangeService;
	private final UserWithdrawalService userWithdrawalService;

	// [F-0102] 내 정보. 앱을 열 때 로그인이 유지되어 있는지 확인하는 용도
	@GetMapping("/api/users/me")
	public MeResponse me(@AuthenticationPrincipal AuthPrincipal principal) {
		return userRepository.findById(principal.userId())
				.map(MeResponse::from)
				.orElseThrow(() -> ApiException.unauthorized("UNAUTHORIZED", "로그인이 필요합니다."));
	}

	// [F-0105] 비밀번호 변경. 임시 비밀번호로 로그인한 상태에서도 가능 (SecurityConfig)
	@PutMapping("/api/users/me/password")
	public ResponseEntity<Void> changePassword(@AuthenticationPrincipal AuthPrincipal principal,
			@Valid @RequestBody PasswordChangeRequest request) {
		passwordChangeService.change(principal, request.currentPassword(), request.newPassword());
		return ResponseEntity.noContent().build();
	}

	// 회원 탈퇴. 모든 기록을 파기하고 되돌릴 수 없음
	// DELETE 대신 POST: 비밀번호를 본문으로 받는데, DELETE 본문은 일부 클라이언트·프록시가 버릴 수 있어서
	@PostMapping("/api/users/me/withdrawal")
	public ResponseEntity<Void> withdraw(@AuthenticationPrincipal AuthPrincipal principal,
			@Valid @RequestBody WithdrawalRequest request) {
		userWithdrawalService.withdrawSelf(principal, request.password());
		return ResponseEntity.noContent().build();
	}
}
