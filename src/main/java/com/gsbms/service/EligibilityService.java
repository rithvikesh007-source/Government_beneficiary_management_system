package com.gsbms.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gsbms.domain.enums.EligibilityResult;
import com.gsbms.dto.eligibility.EligibilityAssessment;
import com.gsbms.dto.eligibility.EligibilityRuleOutcome;
import com.gsbms.entity.Application;
import com.gsbms.entity.Beneficiary;
import com.gsbms.entity.Scheme;
import com.gsbms.entity.SchemeEligibilityRule;
import com.gsbms.repository.SystemSettingRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * Runs the configuration-driven eligibility rules for a scheme against a
 * beneficiary record.
 *
 * <p>The result is advisory. It is stored with the application so that the
 * workspace can explain every comparison, while the final decision remains a
 * manual, audited act by a scheme officer.</p>
 */
@Service
public class EligibilityService {

    public static final String ADVISORY_NOTICE_SETTING = "eligibility.advisory.notice";

    public static final String DEFAULT_ADVISORY_NOTICE =
            "Automated eligibility results are advisory only and are not an official decision.";

    private final ObjectMapper objectMapper;
    private final SystemSettingRepository systemSettingRepository;
    private final BusinessDate businessDate;

    public EligibilityService(ObjectMapper objectMapper,
                              SystemSettingRepository systemSettingRepository,
                              BusinessDate businessDate) {
        this.objectMapper = objectMapper;
        this.systemSettingRepository = systemSettingRepository;
        this.businessDate = businessDate;
    }

    /** Evaluates every active rule without touching the application. */
    public EligibilityAssessment assess(Scheme scheme, Beneficiary beneficiary,
                                        LocalDate onDate) {
        List<SchemeEligibilityRule> rules = scheme.getEligibilityRules().stream()
                .filter(SchemeEligibilityRule::isActive)
                .sorted(Comparator.comparingInt(SchemeEligibilityRule::getDisplayOrder)
                        .thenComparing(SchemeEligibilityRule::getId,
                                Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();

        List<EligibilityRuleOutcome> outcomes = new ArrayList<>();
        int failed = 0;
        for (SchemeEligibilityRule rule : rules) {
            EligibilityRuleEvaluator.RuleEvaluation evaluation =
                    EligibilityRuleEvaluator.evaluate(rule, beneficiary, onDate);
            if (!evaluation.passed()) {
                failed++;
            }
            outcomes.add(new EligibilityRuleOutcome(
                    rule.getId(),
                    rule.getFieldCode(),
                    rule.getOperator(),
                    evaluation.expected(),
                    evaluation.actual(),
                    evaluation.passed(),
                    rule.getFailureMessage(),
                    evaluation.note()));
        }

        EligibilityResult result = failed == 0
                ? EligibilityResult.ELIGIBLE : EligibilityResult.INELIGIBLE;
        return new EligibilityAssessment(result, Instant.now(), List.copyOf(outcomes),
                outcomes.size(), failed, summary(outcomes.size(), failed),
                advisoryNotice());
    }

    /**
     * Evaluates the application's scheme against the beneficiary record and
     * stores the verdict, timestamp and explanation on the application.
     */
    public EligibilityAssessment apply(Application application) {
        EligibilityAssessment assessment = assess(application.getScheme(),
                application.getBeneficiary(), businessDate.today());
        application.setEligibilityResult(assessment.result());
        application.setEligibilityCheckedAt(assessment.checkedAt());
        application.setEligibilityDetails(toJson(assessment));
        return assessment;
    }

    private String advisoryNotice() {
        return systemSettingRepository.findById(ADVISORY_NOTICE_SETTING)
                .map(setting -> setting.getSettingValue())
                .filter(value -> value != null && !value.isBlank())
                .orElse(DEFAULT_ADVISORY_NOTICE);
    }

    private static String summary(int evaluated, int failed) {
        if (evaluated == 0) {
            return "No eligibility conditions are configured for this scheme, so the "
                    + "advisory check has nothing to apply.";
        }
        if (failed == 0) {
            return "The recorded beneficiary details meet all " + evaluated
                    + (evaluated == 1 ? " configured condition." : " configured conditions.");
        }
        return failed + " of " + evaluated + " configured conditions "
                + (failed == 1 ? "is" : "are") + " not met by the recorded beneficiary details.";
    }

    private String toJson(EligibilityAssessment assessment) {
        try {
            return objectMapper.writeValueAsString(assessment.toDetails());
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Unable to serialise eligibility details", ex);
        }
    }
}
