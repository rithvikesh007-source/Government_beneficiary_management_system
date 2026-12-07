package com.gsbms.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.gsbms.domain.enums.BeneficiaryCategory;
import com.gsbms.domain.enums.Gender;
import com.gsbms.domain.enums.RuleField;
import com.gsbms.domain.enums.RuleOperator;
import com.gsbms.entity.Beneficiary;
import com.gsbms.entity.SchemeEligibilityRule;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for the configurable eligibility comparison engine: every field,
 * every supported operator and the "missing detail never passes" rule.
 */
class EligibilityRuleEvaluatorTest {

    private static final LocalDate ON_DATE = LocalDate.of(2026, 6, 15);

    private final Beneficiary beneficiary = beneficiary();

    @Test
    @DisplayName("Age is computed against the supplied business date")
    void evaluatesAge() {
        assertThat(evaluate(RuleField.AGE, RuleOperator.EQ, "36", null).passed()).isTrue();
        assertThat(evaluate(RuleField.AGE, RuleOperator.GTE, "36", null).passed()).isTrue();
        assertThat(evaluate(RuleField.AGE, RuleOperator.GT, "36", null).passed()).isFalse();
        assertThat(evaluate(RuleField.AGE, RuleOperator.LT, "37", null).passed()).isTrue();
        assertThat(evaluate(RuleField.AGE, RuleOperator.LTE, "35", null).passed()).isFalse();
        assertThat(evaluate(RuleField.AGE, RuleOperator.NEQ, "35", null).passed()).isTrue();
        assertThat(evaluate(RuleField.AGE, RuleOperator.BETWEEN, "18", "60").passed()).isTrue();

        EligibilityRuleEvaluator.RuleEvaluation detail =
                evaluate(RuleField.AGE, RuleOperator.GTE, "18", null);
        assertThat(detail.actual()).isEqualTo("36 years");
        assertThat(detail.expected()).isEqualTo("18");
        assertThat(detail.note()).isNull();
    }

    @Test
    @DisplayName("Annual income compares decimals without floating point drift")
    void evaluatesAnnualIncome() {
        assertThat(evaluate(RuleField.ANNUAL_INCOME, RuleOperator.EQ, "250000.50", null).passed())
                .isTrue();
        assertThat(evaluate(RuleField.ANNUAL_INCOME, RuleOperator.LTE, "250000.50", null).passed())
                .isTrue();
        assertThat(evaluate(RuleField.ANNUAL_INCOME, RuleOperator.LT, "250000.50", null).passed())
                .isFalse();
        assertThat(evaluate(RuleField.ANNUAL_INCOME, RuleOperator.BETWEEN, "100000", "300000")
                .passed()).isTrue();
        assertThat(evaluate(RuleField.ANNUAL_INCOME, RuleOperator.BETWEEN, "100000", "200000")
                .passed()).isFalse();
        assertThat(evaluate(RuleField.ANNUAL_INCOME, RuleOperator.GT, "250000.49", null).passed())
                .isTrue();
    }

    @Test
    @DisplayName("Text fields compare case-insensitively and support IN lists")
    void evaluatesTextFields() {
        assertThat(evaluate(RuleField.GENDER, RuleOperator.EQ, "female", null).passed()).isTrue();
        assertThat(evaluate(RuleField.GENDER, RuleOperator.NEQ, "MALE", null).passed()).isTrue();
        assertThat(evaluate(RuleField.CATEGORY, RuleOperator.IN, "SC, obc ,ST", null).passed())
                .isTrue();
        assertThat(evaluate(RuleField.STATE, RuleOperator.EQ, "tamil nadu", null).passed()).isTrue();
        assertThat(evaluate(RuleField.DISTRICT, RuleOperator.NEQ, "Chennai", null).passed()).isTrue();
        assertThat(evaluate(RuleField.OCCUPATION, RuleOperator.IN, "Farmer, Weaver", null).passed())
                .isTrue();
    }

    @Test
    @DisplayName("IN lists tolerate blanks and expected text is normalised for display")
    void formatsExpectedList() {
        EligibilityRuleEvaluator.RuleEvaluation evaluation =
                evaluate(RuleField.CATEGORY, RuleOperator.IN, " SC , , OBC ", null);
        assertThat(evaluation.passed()).isTrue();
        assertThat(evaluation.expected()).isEqualTo("SC, OBC");
    }

    @Test
    @DisplayName("A detail that is not recorded never satisfies a rule")
    void missingTextDetailFails() {
        beneficiary.setOccupation("  ");
        beneficiary.setState(null);

        EligibilityRuleEvaluator.RuleEvaluation occupation =
                evaluate(RuleField.OCCUPATION, RuleOperator.NEQ, "Weaver", null);
        assertThat(occupation.passed()).isFalse();
        assertThat(occupation.actual()).isEqualTo("Not recorded");
        assertThat(occupation.note()).contains("not recorded");

        assertThat(evaluate(RuleField.STATE, RuleOperator.NEQ, "Kerala", null).passed()).isFalse();
    }

    @Test
    @DisplayName("Malformed numeric configuration fails safely with a note")
    void malformedNumericRuleFails() {
        EligibilityRuleEvaluator.RuleEvaluation notANumber =
                evaluate(RuleField.AGE, RuleOperator.GT, "adult", null);
        assertThat(notANumber.passed()).isFalse();
        assertThat(notANumber.note()).contains("not a valid number");

        EligibilityRuleEvaluator.RuleEvaluation missingSecond =
                evaluate(RuleField.AGE, RuleOperator.BETWEEN, "18", "");
        assertThat(missingSecond.passed()).isFalse();
        assertThat(missingSecond.note()).contains("not a valid number");
    }

    @Test
    @DisplayName("Operators that do not fit the field type fail instead of passing silently")
    void incompatibleOperatorsFail() {
        EligibilityRuleEvaluator.RuleEvaluation numericIn =
                evaluate(RuleField.AGE, RuleOperator.IN, "18,20", null);
        assertThat(numericIn.passed()).isFalse();
        assertThat(numericIn.note()).contains("IN operator is not valid");

        EligibilityRuleEvaluator.RuleEvaluation textGreaterThan =
                evaluate(RuleField.GENDER, RuleOperator.GT, "FEMALE", null);
        assertThat(textGreaterThan.passed()).isFalse();
        assertThat(textGreaterThan.note()).contains("not valid for a text field");
    }

    @Test
    @DisplayName("BETWEEN display text names both bounds")
    void formatsBetweenBounds() {
        EligibilityRuleEvaluator.RuleEvaluation evaluation =
                evaluate(RuleField.AGE, RuleOperator.BETWEEN, " 18 ", " 60 ");
        assertThat(evaluation.expected()).isEqualTo("18 and 60");
    }

    private EligibilityRuleEvaluator.RuleEvaluation evaluate(RuleField field, RuleOperator operator,
                                                             String value1, String value2) {
        SchemeEligibilityRule rule = new SchemeEligibilityRule(field, operator, value1, value2,
                "Configured failure message", 1);
        return EligibilityRuleEvaluator.evaluate(rule, beneficiary, ON_DATE);
    }

    private static Beneficiary beneficiary() {
        Beneficiary beneficiary = new Beneficiary("BEN-2026-9001", "Phase Eleven Applicant",
                LocalDate.of(1990, 6, 15));
        beneficiary.setGender(Gender.FEMALE);
        beneficiary.setCategory(BeneficiaryCategory.OBC);
        beneficiary.setState("Tamil Nadu");
        beneficiary.setDistrict("Madurai");
        beneficiary.setOccupation("Weaver");
        beneficiary.setAnnualIncome(new BigDecimal("250000.50"));
        return beneficiary;
    }
}
