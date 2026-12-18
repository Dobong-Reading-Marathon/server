package com.dobong.dobong.privacy;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PrivacyPolicyRepository extends JpaRepository<PrivacyPolicy, Integer> {

	// 시행 중인 버전 중 가장 큰 번호
	Optional<PrivacyPolicy> findFirstByEffectiveFromLessThanEqualOrderByVersionDesc(LocalDate today);

	// 아직 시행 전인 버전 중 가장 작은 번호 (시행 중인 버전이 하나도 없을 때)
	Optional<PrivacyPolicy> findFirstByEffectiveFromAfterOrderByVersionAsc(LocalDate today);

	List<PrivacyPolicy> findAllByOrderByVersionDesc();
}
