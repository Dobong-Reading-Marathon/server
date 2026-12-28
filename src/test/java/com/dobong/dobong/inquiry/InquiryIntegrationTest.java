package com.dobong.dobong.inquiry;

import static org.assertj.core.api.Assertions.assertThat;

import com.dobong.dobong.inquiry.dto.InquiryCreateRequest;
import com.dobong.dobong.inquiry.dto.InquiryCreateResponse;
import com.dobong.dobong.user.UserPurgeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * 질문 남기기를 실제 DB에서 확인한다.
 * 테스트가 끝나면 넣은 데이터를 되돌린다 (@Transactional). 실행 전에 로컬 DB가 켜져 있어야 한다.
 */
@SpringBootTest
@Transactional
class InquiryIntegrationTest {

	@Autowired
	private InquiryService inquiryService;

	@Autowired
	private InquiryRepository inquiryRepository;

	@Autowired
	private UserPurgeRepository userPurgeRepository;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	private long userId;

	@BeforeEach
	void setUp() {
		userId = jdbcTemplate.queryForObject(
				"INSERT INTO users (name, phone, login_id, password_hash, privacy_agreed_at, privacy_agreed_version) VALUES ('질문시험', '01070000601', 't01070000601', 'x', now(), 1) RETURNING id",
				Long.class);
	}

	@Test
	@DisplayName("질문을 남기면 로그인한 회원의 질문으로 저장되고, 답변은 비어 있다")
	void createSavesInquiry() {
		InquiryCreateResponse response = inquiryService.create(userId,
				new InquiryCreateRequest(InquiryCategory.COURSE, "코스를 바꿀 수 있나요?"));

		Inquiry saved = inquiryRepository.findById(response.id()).orElseThrow();
		assertThat(saved.getUserId()).isEqualTo(userId);
		assertThat(saved.getCategory()).isEqualTo(InquiryCategory.COURSE);
		assertThat(saved.getQuestion()).isEqualTo("코스를 바꿀 수 있나요?");
		assertThat(saved.getCreatedAt()).isNotNull();
		assertThat(saved.getAnswer()).isNull();
		assertThat(saved.getAnsweredAt()).isNull();
	}

	@Test
	@DisplayName("질문을 남긴 회원도 탈퇴 파기가 되고, 질문도 함께 지워진다")
	void purgeDeletesInquiries() {
		inquiryService.create(userId, new InquiryCreateRequest(InquiryCategory.PROFILE, "전화번호를 바꾸고 싶어요."));
		assertThat(countInquiries()).isEqualTo(1);

		userPurgeRepository.purge(userId);

		assertThat(countInquiries()).isZero();
		assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM users WHERE id = ?", Long.class, userId)).isZero();
	}

	private long countInquiries() {
		return jdbcTemplate.queryForObject("SELECT count(*) FROM inquiries WHERE user_id = ?", Long.class, userId);
	}
}