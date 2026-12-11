package com.dobong.dobong.auth;

import com.dobong.dobong.auth.dto.FindLoginIdRequest;
import com.dobong.dobong.auth.dto.FindLoginIdResponse;
import com.dobong.dobong.auth.dto.LoginRequest;
import com.dobong.dobong.auth.dto.LoginResponse;
import com.dobong.dobong.auth.dto.SignupRequest;
import com.dobong.dobong.common.ClientIp;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class AuthController {

	private final AuthService authService;
	private final LoginIdFindService loginIdFindService;

	// [F-0101] 회원가입. 가입 직후 로그인 토큰까지 응답
	@PostMapping("/api/auth/signup")
	public ResponseEntity<LoginResponse> signup(@Valid @RequestBody SignupRequest request, HttpServletRequest http) {
		return ResponseEntity.status(HttpStatus.CREATED).body(authService.signup(request, ClientIp.of(http)));
	}

	// [F-0102] 로그인
	@PostMapping("/api/auth/login")
	public LoginResponse login(@Valid @RequestBody LoginRequest request, HttpServletRequest http) {
		boolean rememberMe = Boolean.TRUE.equals(request.rememberMe());
		return authService.login(request.loginId(), request.password(), rememberMe, ClientIp.of(http));
	}

	// 아이디 찾기 (12/11 추가). 일부를 가린 아이디만 응답. 이름·번호가 주소와 로그에 남지 않게 POST
	@PostMapping("/api/auth/login-id/find")
	public FindLoginIdResponse findLoginId(@Valid @RequestBody FindLoginIdRequest request, HttpServletRequest http) {
		return loginIdFindService.find(request.name(), request.phone(), ClientIp.of(http));
	}

	// [F-0102] 로그아웃. 로그인 필요 (SecurityConfig의 /api/** 규칙)
	@PostMapping("/api/auth/logout")
	public ResponseEntity<Void> logout(@AuthenticationPrincipal AuthPrincipal principal) {
		authService.logout(principal);
		return ResponseEntity.noContent().build();
	}
}
