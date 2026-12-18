package com.dobong.dobong.privacy;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ConsentFormSectionRepository extends JpaRepository<ConsentFormSection, Long> {

	List<ConsentFormSection> findByVersionOrderBySortOrderAsc(Integer version);
}
