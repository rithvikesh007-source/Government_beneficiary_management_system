package com.gsbms.repository;

import com.gsbms.entity.SchemeEligibilityRule;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/** Configurable eligibility conditions belonging to a scheme. */
@Repository
public interface SchemeEligibilityRuleRepository extends JpaRepository<SchemeEligibilityRule, Long> {

    List<SchemeEligibilityRule> findBySchemeIdOrderByDisplayOrderAsc(Long schemeId);

    List<SchemeEligibilityRule> findBySchemeIdAndActiveTrueOrderByDisplayOrderAsc(Long schemeId);

    long countBySchemeIdAndActiveTrue(Long schemeId);
}