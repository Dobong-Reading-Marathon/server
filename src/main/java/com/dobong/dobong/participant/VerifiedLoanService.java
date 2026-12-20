package com.dobong.dobong.participant;

import com.dobong.dobong.common.ApiException;
import com.dobong.dobong.participant.dto.LoanInfo;
import com.dobong.dobong.participant.dto.VerifiedLoanCountResponse;
import com.dobong.dobong.progress.ReadingProgressService;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 확인한 대출 권수 저장·수정 (F-0803). 관리자가 완주 승인 전에도 대출 권수를 넣고 고칠 수 있다.
 *
 * 저장할 때 그 시점의 예상 대출 권수(내 서재에 등록한 책 수)를 함께 남긴다.
 * 판정은 "지금 예상 대출 권수 + (확인값 - 확인 당시 예상 대출 권수)"로 한다 ({@link com.dobong.dobong.progress.EnrollmentTarget#loanCount()}).
 */
@Service
@RequiredArgsConstructor
public class VerifiedLoanService {

	private final JdbcTemplate jdbcTemplate;
	private final ParticipantRepository participantRepository;
	private final ReadingProgressService readingProgressService;
	private final Clock clock;

	/**
	 * @param verifiedLoanCount null이면 저장한 값을 지운다
	 */
	@Transactional
	public VerifiedLoanCountResponse save(long enrollmentId, Integer verifiedLoanCount) {
		// 완주 승인과 동시에 바뀌지 않게 참가 신청 행을 잠근다 (완주 승인도 같은 행을 잠근다)
		List<String> status = jdbcTemplate.queryForList(
				"SELECT status FROM enrollments WHERE id = ? FOR UPDATE", String.class, enrollmentId);
		if (status.isEmpty()) {
			throw ApiException.notFound("ENROLLMENT_NOT_FOUND", "참가 신청을 찾을 수 없습니다.");
		}
		// 승인 때 확인한 값은 인증서와 함께 확정된 값이라 고치지 않는다
		if ("COMPLETED".equals(status.get(0))) {
			throw ApiException.conflict("ALREADY_COMPLETED", "이미 완주 승인한 참가자입니다.");
		}

		Instant now = clock.instant();
		if (verifiedLoanCount == null) {
			jdbcTemplate.update("""
					UPDATE enrollments
					   SET verified_loan_count = NULL, verified_loan_expected = NULL, verified_loan_at = NULL, updated_at = ?
					 WHERE id = ?""", Timestamp.from(now), enrollmentId);
		} else {
			jdbcTemplate.update("""
					UPDATE enrollments
					   SET verified_loan_count = ?,
					       verified_loan_expected = (SELECT count(*) FROM enrollment_books WHERE enrollment_id = enrollments.id),
					       verified_loan_at = ?, updated_at = ?
					 WHERE id = ?""", verifiedLoanCount, Timestamp.from(now), Timestamp.from(now), enrollmentId);
		}

		ParticipantRow row = participantRepository.findById(enrollmentId).orElseThrow();
		Participant participant = Participant.of(row, readingProgressService.getProgress(enrollmentId));
		return new VerifiedLoanCountResponse(enrollmentId, participant.completion().status(),
				LoanInfo.of(row.target(), row.verifiedLoanAt()));
	}
}
