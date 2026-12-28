package com.dobong.dobong.inquiry;

import static org.assertj.core.api.Assertions.assertThat;

import com.dobong.dobong.inquiry.dto.AdminInquiryResponse;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * 관리자의 들어온 질문 보기를 실제 DB에서 확인한다.
 * 테스트가 끝나면 넣은 데이터를 되돌린다 (@Transactional). 실행 전에 로컬 DB가 켜져 있어야 한다.
 */
@SpringBootTest
@Transactional
class AdminInquiryIntegrationTest {

	@Autowired
	private AdminInquiryService adminInquiryService;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	// 답변한 질문 (먼저 남긴 질문)
	private long answeredId;

	// 답변 안 된 질문 (나중에 남긴 질문)
	private long waitingId;

	@BeforeEach
	void setUp() {
		long firstUserId = insertUser("관리시험A", "01070000611");
		long secondUserId = insertUser("관리시험B", "01070000612");

		answeredId = insertInquiry(firstUserId, "COURSE", "코스를 바꿀 수 있나요?");
		jdbcTemplate.update("UPDATE inquiries SET answer = ?, answered_at = now() WHERE id = ?",
				"네, 바꿀 수 있습니다.", answeredId);
		waitingId = insertInquiry(secondUserId, "CALENDAR", "독서달력은 어디서 보나요?");
	}

	@Test
	@DisplayName("조건이 없으면 모든 참가자의 질문이 이름과 함께 최신순으로 나온다")
	void getAllInquiries() {
		List<AdminInquiryResponse> responses = onlyMine(adminInquiryService.getInquiries(null));

		assertThat(responses).extracting(AdminInquiryResponse::id).containsExactly(waitingId, answeredId);
		assertThat(responses).extracting(AdminInquiryResponse::userName).containsExactly("관리시험B", "관리시험A");
	}

	@Test
	@DisplayName("answered가 false면 답변 안 된 질문만 나온다")
	void getWaitingInquiries() {
		List<AdminInquiryResponse> responses = adminInquiryService.getInquiries(false);

		assertThat(responses).noneMatch(AdminInquiryResponse::answered);
		assertThat(onlyMine(responses)).extracting(AdminInquiryResponse::id).containsExactly(waitingId);
	}

	@Test
	@DisplayName("answered가 true면 답변한 질문만 답변 내용과 함께 나온다")
	void getAnsweredInquiries() {
		List<AdminInquiryResponse> responses = adminInquiryService.getInquiries(true);

		assertThat(responses).allMatch(AdminInquiryResponse::answered);

		List<AdminInquiryResponse> mine = onlyMine(responses);
		assertThat(mine).extracting(AdminInquiryResponse::id).containsExactly(answeredId);
		assertThat(mine.get(0).answer()).isEqualTo("네, 바꿀 수 있습니다.");
		assertThat(mine.get(0).answeredAt()).isNotNull();
	}

	// 로컬 DB에 원래 있던 질문은 빼고 이 테스트가 넣은 질문만 남기기
	private List<AdminInquiryResponse> onlyMine(List<AdminInquiryResponse> responses) {
		return responses.stream()
				.filter(response -> response.id() == answeredId || response.id() == waitingId)
				.toList();
	}

	private long insertUser(String name, String phone) {
		return jdbcTemplate.queryForObject(
				"INSERT INTO users (name, phone, login_id, password_hash, privacy_agreed_at, privacy_agreed_version) VALUES (?, ?, ?, 'x', now(), 1) RETURNING id",
				Long.class, name, phone, "t" + phone);
	}

	private long insertInquiry(long userId, String category, String question) {
		return jdbcTemplate.queryForObject(
				"INSERT INTO inquiries (user_id, category, question) VALUES (?, ?, ?) RETURNING id",
				Long.class, userId, category, question);
	}
}
