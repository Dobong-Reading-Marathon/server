package com.dobong.dobong.participant;

import com.dobong.dobong.common.ApiException;
import com.dobong.dobong.participant.dto.PagesInfo;
import com.dobong.dobong.participant.dto.VerifiedPagesResponse;
import com.dobong.dobong.progress.ReadingProgress;
import com.dobong.dobong.progress.ReadingProgressService;
import java.sql.Timestamp;
import java.time.Clock;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 확인한 누적 쪽수 저장·수정. 방식은 확인한 대출 권수({@link VerifiedLoanService})와 같다.
 *
 * 저장할 때 그 시점에 앱에 기록한 누적 쪽수를 함께 남긴다. 계산은 {@link VerifiedPages#apply(int)}에 있다.
 */
@Service
@RequiredArgsConstructor
public class VerifiedPagesService {

	private final JdbcTemplate jdbcTemplate;
	private final ParticipantRepository participantRepository;
	private final ReadingProgressService readingProgressService;
	private final Clock clock;

	/**
	 * @param verifiedPages null이면 저장한 값을 지운다
	 */
	@Transactional
	public VerifiedPagesResponse save(long enrollmentId, Integer verifiedPages) {
		// 완주 승인과 동시에 바뀌지 않게 참가 신청 행을 잠근다 (완주 승인도 같은 행을 잠근다)
		List<String> status = jdbcTemplate.queryForList(
				"SELECT status FROM enrollments WHERE id = ? FOR UPDATE", String.class, enrollmentId);
		if (status.isEmpty()) {
			throw ApiException.notFound("ENROLLMENT_NOT_FOUND", "참가 신청을 찾을 수 없습니다.");
		}
		if ("COMPLETED".equals(status.get(0))) {
			throw ApiException.conflict("ALREADY_COMPLETED", "이미 완주 승인한 참가자입니다.");
		}

		ReadingProgress progress = readingProgressService.getProgress(enrollmentId);
		Timestamp now = Timestamp.from(clock.instant());
		if (verifiedPages == null) {
			jdbcTemplate.update("""
					UPDATE enrollments
					   SET verified_pages = NULL, verified_pages_expected = NULL, verified_pages_at = NULL, updated_at = ?
					 WHERE id = ?""", now, enrollmentId);
		} else {
			jdbcTemplate.update("""
					UPDATE enrollments
					   SET verified_pages = ?, verified_pages_expected = ?, verified_pages_at = ?, updated_at = ?
					 WHERE id = ?""", verifiedPages, progress.readPages(), now, now, enrollmentId);
		}

		Participant participant = Participant.of(participantRepository.findById(enrollmentId).orElseThrow(), progress);
		return new VerifiedPagesResponse(enrollmentId, participant.completion().status(), PagesInfo.of(participant));
	}
}
