package com.dobong.dobong.round;

import com.dobong.dobong.common.ApiException;
import com.dobong.dobong.round.dto.AdminRoundItem;
import com.dobong.dobong.round.dto.CourseCreateRequest;
import com.dobong.dobong.round.dto.RoundCreateRequest;
import com.dobong.dobong.round.dto.RoundResponse;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * [F-0806] 회차 관리 (관리자)
 *
 * - 회차 선택 목록: 최근 회차 먼저, 참가자 앱의 현재 회차에 current 표시
 * - 새 회차 만들기: 회차 + 코스 기준을 한 트랜잭션으로 저장. 하나라도 틀리면 아무것도 저장하지 않음
 * - 한 해에 회차 하나. 회차 번호는 1로 저장 (화면은 "2027 회차"처럼 연도만)
 * - 날짜: 운영 시작 ≤ 운영 종료, 신청 시작 ≤ 신청 마감, 신청 마감 ≤ 운영 종료 (DB도 V17에서 검사)
 * - 수정·삭제는 없음 (요구사항·화면에 없음, 12/20 결정)
 * - 모든 관리자 가능. 누가 만들었는지 로그에 adminId
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AdminRoundService {

	static final int ROUND_NO = 1;

	private final RoundRepository roundRepository;
	private final CourseRepository courseRepository;
	private final RoundService roundService;

	@Transactional(readOnly = true)
	public List<AdminRoundItem> list() {
		Long currentId = roundService.findCurrentRound().map(Round::getId).orElse(null);
		return roundRepository.findAllByOrderByYearDescRoundNoDesc().stream()
				.map(r -> AdminRoundItem.from(r, r.getId().equals(currentId)))
				.toList();
	}

	@Transactional(readOnly = true)
	public RoundResponse detail(Long roundId) {
		return roundService.detail(roundId);
	}

	@Transactional
	public RoundResponse create(Long adminId, RoundCreateRequest req) {
		validateDates(req);
		List<String> names = courseNames(req.courses());
		if (roundRepository.existsByYear(req.year())) {
			throw duplicateYear();
		}

		Round round = Round.create(req.year(), ROUND_NO, req.startDate(), req.endDate(), req.applyStart(),
				req.applyEnd());
		try {
			roundRepository.saveAndFlush(round);
		} catch (DataIntegrityViolationException e) {
			// 같은 연도를 동시에 만든 경우 (UNIQUE(year, round_no))
			throw duplicateYear();
		}

		for (int i = 0; i < req.courses().size(); i++) {
			CourseCreateRequest c = req.courses().get(i);
			courseRepository.save(Course.create(round, names.get(i), Boolean.TRUE.equals(c.family()),
					c.targetPages(), c.targetBooks(), c.targetReviews(), i + 1));
		}
		courseRepository.flush();

		log.info("새 회차 저장 adminId={} roundId={} year={} courses={}", adminId, round.getId(), req.year(),
				names.size());
		return roundService.detail(round.getId());
	}

	// ------------------------------------------------------------

	private static void validateDates(RoundCreateRequest req) {
		if (req.startDate().isAfter(req.endDate())) {
			throw invalidDates("운영 시작일이 운영 종료일보다 늦습니다.");
		}
		if (req.applyStart().isAfter(req.applyEnd())) {
			throw invalidDates("신청 시작일이 신청 마감일보다 늦습니다.");
		}
		if (req.applyEnd().isAfter(req.endDate())) {
			throw invalidDates("신청 마감일은 운영 종료일보다 늦을 수 없습니다.");
		}
	}

	// 앞뒤 공백을 지운 이름. 같은 이름이 두 번 있으면 400
	private static List<String> courseNames(List<CourseCreateRequest> courses) {
		List<String> names = courses.stream().map(c -> c.name().strip()).toList();
		Set<String> seen = new HashSet<>();
		for (String name : names) {
			if (!seen.add(name)) {
				throw ApiException.badRequest("DUPLICATE_COURSE_NAME", "같은 이름의 코스가 있습니다: " + name);
			}
		}
		return names;
	}

	private static ApiException invalidDates(String message) {
		return ApiException.badRequest("INVALID_DATES", message);
	}

	private static ApiException duplicateYear() {
		return ApiException.conflict("ROUND_DUPLICATE", "이미 같은 연도의 회차가 있습니다.");
	}
}
