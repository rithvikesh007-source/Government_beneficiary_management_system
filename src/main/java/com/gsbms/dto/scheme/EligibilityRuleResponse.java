package com.gsbms.dto.scheme;

import com.gsbms.domain.enums.RuleField;
import com.gsbms.domain.enums.RuleOperator;

/** One configured eligibility condition. */
public record EligibilityRuleResponse(
        Long id,
        RuleField fieldCode,
        RuleOperator operator,
        String value1,
        String value2,
        String failureMessage,
        int displayOrder,
        boolean active
) {
}