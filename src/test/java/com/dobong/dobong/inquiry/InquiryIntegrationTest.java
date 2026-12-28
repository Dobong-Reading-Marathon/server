package com.dobong.dobong.inquiry;

import static org.assertj.core.api.Assertions.assertThat;

import com.dobong.dobong.inquiry.dto.InquiryCreateRequest;
import com.dobong.dobong.inquiry.dto.InquiryCreateResponse;
import com.dobong.dobong.inquiry.dto.MyInquiryResponse;
import com.dobong.dobong.user.UserPurgeRepository;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * 질문 남기기와 내 질문 보기를 실제 DB에서 확인한다.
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
		userId = insertUser("질문시험", "01070000601");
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

	@Test
	@DisplayName("내 질문만 최신순으로 나오고, 번호는 먼저 한 질문이 1번이다")
	void getMyInquiriesReturnsOnlyMine() {
		long otherUserId = insertUser("다른회원", "01070000602");
		inquiryService.create(userId, new InquiryCreateRequest(InquiryCategory.COURSE, "첫 질문"));
		inquiryService.create(otherUserId, new InquiryCreateRequest(InquiryCategory.ETC, "다른 회원 질문"));
		inquiryService.create(userId, new InquiryCreateRequest(InquiryCategory.CALENDAR, "두 번째 질문"));

		List<MyInquiryResponse> result = inquiryService.getMyInquiries(userId);

		assertThat(result).extracting(MyInquiryResponse::question).containsExactly("두 번째 질문", "첫 질문");
		assertThat(result).extracting(MyInquiryResponse::myNo).containsExactly(2, 1);
	}

	@Test
	@DisplayName("답변이 달린 질문은 답변과 함께 나오고, 답변 전 질문은 비어 있다")
	void getMyInquiriesShowsAnswer() {
		jdbcTemplate.update(
				"INSERT INTO inquiries (user_id, category, question, answer, answered_at) VALUES (?, 'COURSE', '답변된 질문', '답변입니다.', now())",
				userId);
		inquiryService.create(userId, new InquiryCreateRequest(InquiryCategory.COURSE, "답변 전 질문"));

		List<MyInquiryResponse> result = inquiryService.getMyInquiries(userId);

		assertThat(result).hasSize(2);
		MyInquiryResponse waiting = result.get(0);
		assertThat(waiting.answered()).isFalse();
		assertThat(waiting.answer()).isNull();
		assertThat(waiting.answeredAt()).isNull();

		MyInquiryResponse answered = result.get(1);
		assertThat(answered.answered()).isTrue();
		assertThat(answered.answer()).isEqualTo("답변입니다.");
		assertThat(answered.answeredAt()).isNotNull();
	}

	@Test
	@DisplayName("질문이 없으면 빈 목록이 나온다")
	void getMyInquiriesReturnsEmpty() {
		assertThat(inquiryService.getMyInquiries(userId)).isEmpty();
	}

	private long insertUser(String name, String phone) {
		return jdbcTemplate.queryForObject(
				"INSERT INTO users (name, phone, login_id, password_hash, privacy_agreed_at, privacy_agreed_version) VALUES (?, ?, ?, 'x', now(), 1) RETURNING id",
				Long.class, name, phone, "t" + phone);
	}

	private long countInquiries() {
		return jdbcTemplate.queryForObject("SELECT count(*) FROM inquiries WHERE user_id = ?", Long.class, userId);
	}
}