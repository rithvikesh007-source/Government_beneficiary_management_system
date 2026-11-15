package com.gsbms.dto.eligibility;

import com.gsbms.domain.enums.EligibilityResult;
import com.gsbms.domain.enums.RuleField;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Advisory eligibility assessment for one application. The assessment is
 * persisted on the application as an explanation document so verifiers and
 * auditors can see the recorded values that were compared, not just a verdict.
 */
public record EligibilityAssessment(
        EligibilityResult result,
        Instant checkedAt,
        List<EligibilityRuleOutcome> rules,
        int rulesEvaluated,
        int rulesFailed,
        String summary,
        String advisoryNotice
) {

    /** Details document stored in {@code applications.eligibility_details}. */
    public Map<String, Object> toDetails() {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("checkedAt", checkedAt.toString());
        details.put("result", result.name());
        details.put("summary", summary);
        details.put("advisoryNotice", advisoryNotice);
        details.put("rulesEvaluated", rulesEvaluated);
        details.put("rulesFailed", rulesFailed);

        List<Map<String, Object>> ruleRows = new ArrayList<>();
        for (EligibilityRuleOutcome rule : rules) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("ruleId", rule.ruleId());
            row.put("field", rule.fieldCode().name());
            row.put("fieldLabel", label(rule.fieldCode()));
            row.put("operator", rule.operator().name());
            row.put("expected", rule.expected());
            row.put("actual", rule.actual());
            row.put("passed", rule.passed());
            row.put("failureMessage", rule.failureMessage());
            if (rule.note() != null) {
                row.put("note", rule.note());
            }
            ruleRows.add(row);
        }
        details.put("rules", ruleRows);
        return details;
    }

    private static String label(RuleField field) {
        return switch (field) {
            case AGE -> "Age";
            case GENDER -> "Gender";
            case ANNUAL_INCOME -> "Annual household income";
            case CATEGORY -> "Social category";
            case STATE -> "State";
            case DISTRICT -> "District";
            case OCCUPATION -> "Occupation";
        };
    }
}
