package com.dobong.dobong.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.dobong.dobong.common.ApiException;
import com.dobong.dobong.user.User;
import com.dobong.dobong.user.UserRepository;
import java.text.Normalizer;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class LoginIdFindServiceTest {

	private static final Instant NOW = Instant.parse("2027-03-02T01:00:00Z");
	private static final String PHONE = "01012345678";
	private static final String IP = "203.0.113.7";

	private final UserRepository userRepository = mock(UserRepository.class);
	// 테스트용 한도: IP 3번, 전화번호 2번
	private final LoginIdFindService service = new LoginIdFindService(userRepository,
			new LoginIdFindProperties(3, Duration.ofMinutes(10), 2, Duration.ofHours(1)),
			Clock.fixed(NOW, ZoneId.of("Asia/Seoul")));

	@BeforeEach
	void setUp() {
		User user = User.create("hong123", "홍길동", PHONE, "hash", null, false, 1, NOW);
		when(userRepository.findByPhone(PHONE)).thenReturn(Optional.of(user));
	}

	@Test
	@DisplayName("이름과 번호가 맞으면 가운데를 가린 아이디를 준다 (번호 하이픈, 이름 앞뒤 공백 무시)")
	void found() {
		assertThat(service.find(" 홍길동 ", "010-1234-5678", IP).maskedLoginId()).isEqualTo("hon**23");
	}

	@Test
	@DisplayName("한글 조합 방식(NFD)이 달라도 같은 이름으로 본다")
	void nfdName() {
		String nfd = Normalizer.normalize("홍길동", Normalizer.Form.NFD);
		assertThat(service.find(nfd, PHONE, IP).maskedLoginId()).isEqualTo("hon**23");
	}

	@Test
	@DisplayName("이름이 틀린 경우, 없는 번호, 형식이 틀린 번호는 모두 같은 404")
	void notFoundSameResponse() {
		ApiException wrongName = catchApi(() -> service.find("홍길순", PHONE, IP));
		ApiException unknown = catchApi(() -> service.find("홍길동", "01099998888", "198.51.100.1"));
		ApiException badFormat = catchApi(() -> service.find("홍길동", "12345", "198.51.100.2"));

		for (ApiException e : new ApiException[] {wrongName, unknown, badFormat}) {
			assertThat(e.getCode()).isEqualTo("LOGIN_ID_NOT_FOUND");
			assertThat(e.getMessage()).isEqualTo(LoginIdFindService.NOT_FOUND_MESSAGE);
		}
	}

	@Test
	@DisplayName("같은 IP는 한도를 넘으면 429. 다른 IP는 영향 없음")
	void ipLimit() {
		for (int i = 0; i < 3; i++) {
			String other = "0101111000" + i;
			catchApi(() -> service.find("아무개", other, IP)); // 실패도 셈
		}
		assertThatThrownBy(() -> service.find("홍길동", PHONE, IP))
				.isInstanceOf(ApiException.class).extracting("code").isEqualTo("TOO_MANY_REQUESTS");
		assertThat(service.find("홍길동", PHONE, "198.51.100.9").maskedLoginId()).isEqualTo("hon**23");
	}

	@Test
	@DisplayName("같은 전화번호는 IP를 바꿔도 한도를 넘으면 429 (실패도 셈)")
	void phoneLimit() {
		service.find("홍길동", PHONE, "198.51.100.1");
		catchApi(() -> service.find("홍길순", PHONE, "198.51.100.2"));

		assertThatThrownBy(() -> service.find("홍길동", PHONE, "198.51.100.3"))
				.isInstanceOf(ApiException.class).extracting("code").isEqualTo("TOO_MANY_REQUESTS");
	}

	@Test
	@DisplayName("형식이 틀린 번호는 DB를 조회하지 않는다")
	void badPhoneNoLookup() {
		catchApi(() -> service.find("홍길동", "abc", IP));
		verify(userRepository, never()).findByPhone(any());
	}

	@Test
	@DisplayName("가리기: 가운데 1/3(최소 2자)만 *, 글자 수 유지")
	void mask() {
		assertThat(LoginIdFindService.mask("hong")).isEqualTo("h**g");
		assertThat(LoginIdFindService.mask("abcde")).isEqualTo("ab**e");
		assertThat(LoginIdFindService.mask("abcdef")).isEqualTo("ab**ef");
		assertThat(LoginIdFindService.mask("hong123")).isEqualTo("hon**23");
		assertThat(LoginIdFindService.mask("hong2027")).isEqualTo("hon***27");
		assertThat(LoginIdFindService.mask("reader_2027")).isEqualTo("read****027");
		assertThat(LoginIdFindService.mask("kimdobong_reader2027")).isEqualTo("kimdobo*******er2027");
		assertThat(LoginIdFindService.mask("ab")).isEqualTo("**");
	}

	private static ApiException catchApi(Runnable r) {
		try {
			r.run();
		} catch (ApiException e) {
			return e;
		}
		throw new AssertionError("ApiException이 나야 함");
	}
}
