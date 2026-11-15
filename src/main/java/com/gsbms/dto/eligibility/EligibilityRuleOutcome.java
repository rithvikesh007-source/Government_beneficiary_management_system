package com.gsbms.dto.eligibility;

import com.gsbms.domain.enums.RuleField;
import com.gsbms.domain.enums.RuleOperator;

/**
 * The outcome of comparing one configured rule with the beneficiary record.
 * The expected value is rendered for display so the workspace can explain
 * exactly why a condition did or did not pass.
 */
public record EligibilityRuleOutcome(
        Long ruleId,
        RuleField fieldCode,
        RuleOperator operator,
        String expected,
        String actual,
        boolean passed,
        String failureMessage,
        String note
) {
}
