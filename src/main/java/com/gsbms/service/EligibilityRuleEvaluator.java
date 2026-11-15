package com.gsbms.service;

import com.gsbms.domain.enums.RuleField;
import com.gsbms.domain.enums.RuleOperator;
import com.gsbms.entity.Beneficiary;
import com.gsbms.entity.SchemeEligibilityRule;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Locale;

/**
 * Compares one configured eligibility rule with a beneficiary record.
 *
 * <p>Only the field and operator combinations accepted by
 * {@link EligibilityRuleValidator} are handled. Numeric fields compare
 * {@link BigDecimal} values; text fields compare case-insensitively. A text
 * detail that is not recorded on the beneficiary record never satisfies a rule,
 * so a missing occupation cannot silently pass an "in list" condition.</p>
 */
public final class EligibilityRuleEvaluator {

    private EligibilityRuleEvaluator() {
    }

    /** Outcome of one comparison, with display-ready values. */
    public record RuleEvaluation(boolean passed, String expected, String actual, String note) {
    }

    public static RuleEvaluation evaluate(SchemeEligibilityRule rule, Beneficiary beneficiary,
                                          LocalDate onDate) {
        return switch (rule.getFieldCode()) {
            case AGE -> numeric(rule, BigDecimal.valueOf(beneficiary.getAge(onDate)), " years");
            case ANNUAL_INCOME -> numeric(rule, beneficiary.getAnnualIncome(), "");
            case GENDER -> text(rule, beneficiary.getGender().name());
            case CATEGORY -> text(rule, beneficiary.getCategory().name());
            case STATE -> text(rule, beneficiary.getState());
            case DISTRICT -> text(rule, beneficiary.getDistrict());
            case OCCUPATION -> text(rule, beneficiary.getOccupation());
        };
    }

    private static RuleEvaluation numeric(SchemeEligibilityRule rule, BigDecimal actual,
                                          String unit) {
        String actualText = actual.toPlainString() + unit;
        String expected = expectedText(rule);
        if (rule.getOperator() == RuleOperator.IN) {
            return new RuleEvaluation(false, expected, actualText,
                    "The IN operator is not valid for a numeric field.");
        }
        BigDecimal value1 = parse(rule.getValue1());
        BigDecimal value2 = parse(rule.getValue2());
        if (value1 == null || (rule.getOperator() == RuleOperator.BETWEEN && value2 == null)) {
            return new RuleEvaluation(false, expected, actualText,
                    "The configured rule value is not a valid number.");
        }
        boolean passed = switch (rule.getOperator()) {
            case EQ -> actual.compareTo(value1) == 0;
            case NEQ -> actual.compareTo(value1) != 0;
            case GT -> actual.compareTo(value1) > 0;
            case GTE -> actual.compareTo(value1) >= 0;
            case LT -> actual.compareTo(value1) < 0;
            case LTE -> actual.compareTo(value1) <= 0;
            case BETWEEN -> actual.compareTo(value1) >= 0 && actual.compareTo(value2) <= 0;
            case IN -> false;
        };
        return new RuleEvaluation(passed, expected, actualText, null);
    }

    private static RuleEvaluation text(SchemeEligibilityRule rule, String actualValue) {
        String expected = expectedText(rule);
        String actual = displayText(actualValue);
        if (actual.isEmpty()) {
            return new RuleEvaluation(false, expected, "Not recorded",
                    "This detail is not recorded on the beneficiary record.");
        }
        RuleOperator operator = rule.getOperator();
        if (operator != RuleOperator.EQ && operator != RuleOperator.NEQ
                && operator != RuleOperator.IN) {
            return new RuleEvaluation(false, expected, actual,
                    "The " + operator + " operator is not valid for a text field.");
        }
        String actualKey = normalize(actual);
        boolean passed = switch (operator) {
            case EQ -> actualKey.equals(normalize(rule.getValue1()));
            case NEQ -> !actualKey.equals(normalize(rule.getValue1()));
            case IN -> Arrays.stream(normalize(rule.getValue1()).split(","))
                    .map(String::trim)
                    .filter(part -> !part.isEmpty())
                    .anyMatch(part -> part.equals(actualKey));
            default -> false;
        };
        return new RuleEvaluation(passed, expected, actual, null);
    }

    private static String expectedText(SchemeEligibilityRule rule) {
        String value1 = displayText(rule.getValue1());
        if (rule.getOperator() == RuleOperator.BETWEEN) {
            return value1 + " and " + displayText(rule.getValue2());
        }
        if (rule.getOperator() == RuleOperator.IN) {
            return Arrays.stream(value1.split(","))
                    .map(String::trim)
                    .filter(part -> !part.isEmpty())
                    .reduce((left, right) -> left + ", " + right)
                    .orElse(value1);
        }
        return value1;
    }

    private static BigDecimal parse(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return new BigDecimal(value.trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static String normalize(String value) {
        return displayText(value).toUpperCase(Locale.ROOT);
    }

    private static String displayText(String value) {
        return value == null ? "" : value.trim();
    }
}
