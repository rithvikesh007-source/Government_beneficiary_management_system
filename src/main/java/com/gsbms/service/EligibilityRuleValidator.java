package com.gsbms.service;

import com.gsbms.dto.common.ApiError.FieldErrorDetail;
import com.gsbms.dto.scheme.EligibilityRuleRequest;
import com.gsbms.domain.enums.RuleField;
import com.gsbms.domain.enums.RuleOperator;
import com.gsbms.exception.ApiException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.http.HttpStatus;

/**
 * Validates configurable eligibility rules against the field type they target.
 * Operators that make no sense for a field (for example {@code GT} on gender)
 * are rejected instead of being silently ignored by the later rule engine.
 */
public final class EligibilityRuleValidator {

    private static final Set<RuleOperator> NUMERIC_OPERATORS = EnumSet.of(
            RuleOperator.EQ, RuleOperator.NEQ, RuleOperator.GT, RuleOperator.GTE,
            RuleOperator.LT, RuleOperator.LTE, RuleOperator.BETWEEN);

    private static final Set<RuleOperator> TEXT_OPERATORS = EnumSet.of(
            RuleOperator.EQ, RuleOperator.NEQ, RuleOperator.IN);

    private EligibilityRuleValidator() {
    }

    public static void validate(List<EligibilityRuleRequest> rules) {
        List<FieldErrorDetail> errors = new ArrayList<>();
        for (int index = 0; index < rules.size(); index++) {
            EligibilityRuleRequest rule = rules.get(index);
            String prefix = "rules[" + index + "].";
            boolean numeric = isNumeric(rule.fieldCode());
            Set<RuleOperator> allowed = numeric ? NUMERIC_OPERATORS : TEXT_OPERATORS;
            if (!allowed.contains(rule.operator())) {
                errors.add(new FieldErrorDetail(prefix + "operator",
                        "Operator " + rule.operator() + " cannot be used with "
                                + rule.fieldCode() + "."));
            }
            if (rule.operator() == RuleOperator.BETWEEN) {
                if (isBlank(rule.value2())) {
                    errors.add(new FieldErrorDetail(prefix + "value2",
                            "A second numeric value is required for BETWEEN."));
                } else if (numeric) {
                    validateNumber(rule.value2(), prefix + "value2", errors);
                }
            }
            if (numeric && rule.operator() != RuleOperator.IN) {
                validateNumber(rule.value1(), prefix + "value1", errors);
            }
            if (rule.operator() == RuleOperator.IN && numeric) {
                errors.add(new FieldErrorDetail(prefix + "operator",
                        "IN is only supported for text fields."));
            }
            if (!isBlank(rule.value2()) && rule.operator() != RuleOperator.BETWEEN) {
                errors.add(new FieldErrorDetail(prefix + "value2",
                        "A second value is only used with BETWEEN."));
            }
        }
        if (!errors.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_ELIGIBILITY_RULE",
                    "One or more eligibility rules are invalid.", errors);
        }
    }

    private static boolean isNumeric(RuleField field) {
        return field == RuleField.AGE || field == RuleField.ANNUAL_INCOME;
    }

    private static void validateNumber(String value, String field,
                                       List<FieldErrorDetail> errors) {
        try {
            BigDecimal number = new BigDecimal(value.trim());
            if (number.scale() > 2) {
                errors.add(new FieldErrorDetail(field,
                        "Numeric rule values may have at most two decimal places."));
            }
        } catch (NumberFormatException ex) {
            errors.add(new FieldErrorDetail(field, "A numeric value is required."));
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    static String normalizeList(String value) {
        return value == null ? null
                : java.util.Arrays.stream(value.split(","))
                        .map(String::trim)
                        .filter(part -> !part.isEmpty())
                        .map(part -> part.toUpperCase(Locale.ROOT))
                        .reduce((a, b) -> a + "," + b)
                        .orElse("");
    }
}