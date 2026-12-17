package com.dobong.dobong.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.dobong.dobong.admin.dto.AdminTemporaryPasswordResponse;
import com.dobong.dobong.auth.PasswordPolicy;
import com.dobong.dobong.common.ApiException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

class AdminAccountServiceTest {

	private static final Instant NOW = Instant.parse("2027-01-05T01:00:00Z");
	private static final Long SUPER_ID = 1L;

	private final AdminRepository adminRepository = mock(AdminRepository.class);
	private final AdminSessionService sessionService = mock(AdminSessionService.class);
	// 테스트 속도를 위해 cost 4
	private final PasswordEncoder encoder = new BCryptPasswordEncoder(4);
	private final AdminAccountService service = new AdminAccountService(adminRepository, sessionService, encoder,
			new PasswordResetProperties(Duration.ofDays(3)), Clock.fixed(NOW, ZoneId.of("Asia/Seoul")));

	private Admin superAdmin;
	private Admin staff;

	@BeforeEach
	void setUp() {
		superAdmin = admin(SUPER_ID, "head01", AdminRole.SUPER);
		staff = admin(2L, "staff01", AdminRole.STAFF);
		when(adminRepository.findById(SUPER_ID)).thenReturn(Optional.of(superAdmin));
		when(adminRepository.findById(2L)).thenReturn(Optional.of(staff));
		when(adminRepository.findById(99L)).thenReturn(Optional.empty());
		when(adminRepository.saveAndFlush(any())).thenAnswer(inv -> {
			Admin a = inv.getArgument(0);
			if (a.getId() == null) {
				ReflectionTestUtils.setField(a, "id", 10L);
			}
			return a;
		});
	}

	private Admin admin(Long id, String loginId, AdminRole role) {
		Admin a = new Admin();
		ReflectionTestUtils.setField(a, "id", id);
		ReflectionTestUtils.setField(a, "loginId", loginId);
		ReflectionTestUtils.setField(a, "name", "관리자" + id);
		ReflectionTestUtils.setField(a, "passwordHash", encoder.encode("old-pass-2027!"));
		ReflectionTestUtils.setField(a, "role", role);
		return a;
	}

	@Test
	@DisplayName("추가: 아이디는 소문자로, 임시 비밀번호 상태·3일 만료·만든 관리자를 저장하고 원문은 응답에만")
	void create() {
		AdminTemporaryPasswordResponse res = service.create(SUPER_ID, " Kim_Lib ", " 김관리 ", AdminRole.STAFF);

		ArgumentCaptor<Admin> saved = ArgumentCaptor.forClass(Admin.class);
		verify(adminRepository).saveAndFlush(saved.capture());
		Admin a = saved.getValue();
		assertThat(a.getLoginId()).isEqualTo("kim_lib");
		assertThat(a.getName()).isEqualTo("김관리");
		assertThat(a.getRole()).isEqualTo(AdminRole.STAFF);
		assertThat(a.isMustChangePassword()).isTrue();
		assertThat(a.getTempPasswordExpiresAt()).isEqualTo(NOW.plus(Duration.ofDays(3)));
		assertThat(a.getCreatedBy()).isEqualTo(SUPER_ID);
		assertThat(a.isActive()).isTrue();

		assertThat(res.id()).isEqualTo(10L);
		assertThat(res.loginId()).isEqualTo("kim_lib");
		assertThat(a.getPasswordHash()).isNotEqualTo(res.temporaryPassword());
		assertThat(encoder.matches(res.temporaryPassword(), a.getPasswordHash())).isTrue();
		PasswordPolicy.validate(res.temporaryPassword(), null);
		assertThat(res.toString()).doesNotContain(res.temporaryPassword()).doesNotContain("kim_lib");
	}

	@Test
	@DisplayName("추가: 관리자는 admin으로 시작하는 아이디도 쓸 수 있다 (참가자 금지 목록은 적용 안 함)")
	void createAdminPrefixedId() {
		assertThat(service.create(SUPER_ID, "admin_kim", "김관리", AdminRole.SUPER).loginId()).isEqualTo("admin_kim");
	}

	@Test
	@DisplayName("추가: 아이디 형식이 틀리면 400 INVALID_LOGIN_ID, 저장 안 함")
	void createInvalidLoginId() {
		assertThat(catchApi(() -> service.create(SUPER_ID, "kim-lib", "김관리", AdminRole.STAFF)).getCode())
				.isEqualTo("INVALID_LOGIN_ID");
		assertThat(catchApi(() -> service.create(SUPER_ID, "1kim", "김관리", AdminRole.STAFF)).getCode())
				.isEqualTo("INVALID_LOGIN_ID");
		verify(adminRepository, never()).saveAndFlush(any());
	}

	@Test
	@DisplayName("추가: 이름이 공백뿐이면 400")
	void createBlankName() {
		assertThat(catchApi(() -> service.create(SUPER_ID, "kim_lib", "   ", AdminRole.STAFF)).getCode())
				.isEqualTo("INVALID_INPUT");
	}

	@Test
	@DisplayName("추가: 이미 있는 아이디면 409, 동시에 만들어 DB에서 걸려도 409")
	void createDuplicate() {
		when(adminRepository.existsByLoginId("staff01")).thenReturn(true);
		assertThat(catchApi(() -> service.create(SUPER_ID, "staff01", "김관리", AdminRole.STAFF)).getCode())
				.isEqualTo("DUPLICATE_LOGIN_ID");

		doThrow(new DataIntegrityViolationException("dup")).when(adminRepository).saveAndFlush(any());
		assertThat(catchApi(() -> service.create(SUPER_ID, "kim_lib", "김관리", AdminRole.STAFF)).getCode())
				.isEqualTo("DUPLICATE_LOGIN_ID");
	}

	@Test
	@DisplayName("중지: 중지 시각과 관리자를 기록하고 그 계정의 로그인을 모두 해제")
	void disable() {
		service.disable(SUPER_ID, 2L);

		assertThat(staff.isActive()).isFalse();
		assertThat(staff.getDisabledAt()).isEqualTo(NOW);
		assertThat(staff.getDisabledBy()).isEqualTo(SUPER_ID);
		verify(sessionService).revokeAllForAdmin(2L);
	}

	@Test
	@DisplayName("중지: 자기 계정은 400, 없는 계정은 404")
	void disableSelfOrMissing() {
		assertThat(catchApi(() -> service.disable(SUPER_ID, SUPER_ID)).getCode()).isEqualTo("CANNOT_CHANGE_SELF");
		assertThat(catchApi(() -> service.disable(SUPER_ID, 99L)).getCode()).isEqualTo("ADMIN_NOT_FOUND");
		verify(sessionService, never()).revokeAllForAdmin(anyLong());
	}

	@Test
	@DisplayName("중지: 이미 중지된 계정은 그대로 성공 (기록을 덮어쓰지 않음)")
	void disableTwice() {
		staff.disable(3L, NOW.minusSeconds(60));

		service.disable(SUPER_ID, 2L);

		assertThat(staff.getDisabledBy()).isEqualTo(3L);
		verify(adminRepository, never()).saveAndFlush(any());
	}

	@Test
	@DisplayName("중지: 사용 중인 최고 관리자가 그 계정뿐이면 409, 다른 최고 관리자가 있으면 성공")
	void lastSuperAdmin() {
		Admin otherSuper = admin(3L, "head02", AdminRole.SUPER);
		when(adminRepository.findById(3L)).thenReturn(Optional.of(otherSuper));

		when(adminRepository.lockActiveByRole(AdminRole.SUPER)).thenReturn(List.of(otherSuper));
		assertThat(catchApi(() -> service.disable(SUPER_ID, 3L)).getCode()).isEqualTo("LAST_SUPER_ADMIN");
		assertThat(otherSuper.isActive()).isTrue();

		when(adminRepository.lockActiveByRole(AdminRole.SUPER)).thenReturn(List.of(superAdmin, otherSuper));
		service.disable(SUPER_ID, 3L);
		assertThat(otherSuper.isActive()).isFalse();
	}

	@Test
	@DisplayName("다시 사용: 중지 기록을 지움")
	void enable() {
		staff.disable(SUPER_ID, NOW.minusSeconds(60));

		service.enable(SUPER_ID, 2L);

		assertThat(staff.isActive()).isTrue();
		assertThat(staff.getDisabledBy()).isNull();
	}

	@Test
	@DisplayName("비밀번호 초기화: 임시 비밀번호·3일 만료·잠금 해제·로그인 해제")
	void resetPassword() {
		ReflectionTestUtils.setField(staff, "failedLoginCount", 5);
		ReflectionTestUtils.setField(staff, "lockedUntil", NOW.plusSeconds(600));

		AdminTemporaryPasswordResponse res = service.resetPassword(SUPER_ID, 2L);

		assertThat(staff.isMustChangePassword()).isTrue();
		assertThat(staff.getTempPasswordExpiresAt()).isEqualTo(NOW.plus(Duration.ofDays(3)));
		assertThat(staff.isLocked(NOW)).isFalse();
		assertThat(staff.getFailedLoginCount()).isZero();
		assertThat(encoder.matches(res.temporaryPassword(), staff.getPasswordHash())).isTrue();
		assertThat(res.loginId()).isEqualTo("staff01");
		verify(sessionService).revokeAllForAdmin(2L);
	}

	@Test
	@DisplayName("비밀번호 초기화: 자기 계정 400, 중지된 계정 409, 없는 계정 404")
	void resetPasswordErrors() {
		assertThat(catchApi(() -> service.resetPassword(SUPER_ID, SUPER_ID)).getCode()).isEqualTo("CANNOT_CHANGE_SELF");
		assertThat(catchApi(() -> service.resetPassword(SUPER_ID, 99L)).getCode()).isEqualTo("ADMIN_NOT_FOUND");
		staff.disable(SUPER_ID, NOW);
		assertThat(catchApi(() -> service.resetPassword(SUPER_ID, 2L)).getCode()).isEqualTo("ADMIN_DISABLED");
		verify(sessionService, never()).revokeAllForAdmin(anyLong());
	}

	private static ApiException catchApi(Runnable call) {
		Throwable t = catchThrowable(call::run);
		assertThat(t).isInstanceOf(ApiException.class);
		return (ApiException) t;
	}
}
