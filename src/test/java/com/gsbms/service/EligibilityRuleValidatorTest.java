package com.gsbms.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.gsbms.domain.enums.RuleField;
import com.gsbms.domain.enums.RuleOperator;
import com.gsbms.dto.scheme.EligibilityRuleRequest;
import com.gsbms.exception.ApiException;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

/**
 * Unit tests for eligibility-rule configuration validation. Invalid
 * combinations must be rejected when the scheme is saved, not silently ignored
 * during an application decision.
 */
class EligibilityRuleValidatorTest {

    @Test
    @DisplayName("Valid numeric and text rules pass validation")
    void acceptsValidRules() {
        assertThatCode(() -> EligibilityRuleValidator.validate(List.of(
                rule(RuleField.AGE, RuleOperator.GTE, "18", null),
                rule(RuleField.ANNUAL_INCOME, RuleOperator.BETWEEN, "0", "250000.00"),
                rule(RuleField.CATEGORY, RuleOperator.IN, "SC,ST,OBC", null),
                rule(RuleField.STATE, RuleOperator.EQ, "Tamil Nadu", null),
                rule(RuleField.GENDER, RuleOperator.NEQ, "OTHER", null),
                rule(RuleField.OCCUPATION, RuleOperator.EQ, "Weaver", null))))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("An empty rule list is valid")
    void acceptsEmptyList() {
        assertThatCode(() -> EligibilityRuleValidator.validate(List.of()))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("A numeric-only operator on a text field is rejected")
    void rejectsNumericOperatorOnTextField() {
        assertThatThrownBy(() -> EligibilityRuleValidator.validate(List.of(
                rule(RuleField.GENDER, RuleOperator.GT, "FEMALE", null))))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(ex.getCode()).isEqualTo("INVALID_ELIGIBILITY_RULE");
                    assertThat(ex.getFieldErrors()).extracting(error -> error.field())
                            .containsExactly("rules[0].operator");
                    assertThat(ex.getFieldErrors().get(0).message())
                            .contains("GT").contains("GENDER");
                });
    }

    @Test
    @DisplayName("IN on a numeric field is rejected")
    void rejectsInOnNumericField() {
        assertThatThrownBy(() -> EligibilityRuleValidator.validate(List.of(
                rule(RuleField.AGE, RuleOperator.IN, "18,21", null))))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getFieldErrors()).extracting(error -> error.field())
                            .contains("rules[0].operator");
                    assertThat(ex.getFieldErrors()).extracting(error -> error.message())
                            .contains("IN is only supported for text fields.");
                });
    }

    @Test
    @DisplayName("BETWEEN requires a second value")
    void requiresSecondBetweenValue() {
        assertThatThrownBy(() -> EligibilityRuleValidator.validate(List.of(
                rule(RuleField.AGE, RuleOperator.BETWEEN, "18", "  "))))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getFieldErrors()).extracting(error -> error.field())
                            .containsExactly("rules[0].value2");
                    assertThat(ex.getFieldErrors().get(0).message())
                            .isEqualTo("A second numeric value is required for BETWEEN.");
                });
    }

    @Test
    @DisplayName("Numeric values must parse and use at most two decimals")
    void validatesNumericValues() {
        assertThatThrownBy(() -> EligibilityRuleValidator.validate(List.of(
                rule(RuleField.ANNUAL_INCOME, RuleOperator.GT, "many", null))))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getFieldErrors()).extracting(error -> error.field())
                            .containsExactly("rules[0].value1");
                    assertThat(ex.getFieldErrors().get(0).message())
                            .isEqualTo("A numeric value is required.");
                });

        assertThatThrownBy(() -> EligibilityRuleValidator.validate(List.of(
                rule(RuleField.ANNUAL_INCOME, RuleOperator.LTE, "100.123", null))))
                .isInstanceOfSatisfying(ApiException.class, ex ->
                        assertThat(ex.getFieldErrors()).extracting(error -> error.message())
                                .contains("Numeric rule values may have at most two decimal places."));

        assertThatThrownBy(() -> EligibilityRuleValidator.validate(List.of(
                rule(RuleField.AGE, RuleOperator.BETWEEN, "18", "sixty"))))
                .isInstanceOfSatisfying(ApiException.class, ex ->
                        assertThat(ex.getFieldErrors()).extracting(error -> error.field())
                                .contains("rules[0].value2"));
    }

    @Test
    @DisplayName("A second value without BETWEEN is rejected")
    void rejectsUnusedSecondValue() {
        assertThatThrownBy(() -> EligibilityRuleValidator.validate(List.of(
                rule(RuleField.STATE, RuleOperator.EQ, "Tamil Nadu", "Kerala"))))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getFieldErrors()).extracting(error -> error.field())
                            .containsExactly("rules[0].value2");
                    assertThat(ex.getFieldErrors().get(0).message())
                            .isEqualTo("A second value is only used with BETWEEN.");
                });
    }

    @Test
    @DisplayName("Every invalid rule is reported with its own index")
    void reportsAllRulesWithIndexes() {
        assertThatThrownBy(() -> EligibilityRuleValidator.validate(List.of(
                rule(RuleField.AGE, RuleOperator.GT, "18", null),
                rule(RuleField.GENDER, RuleOperator.LT, "FEMALE", null),
                rule(RuleField.ANNUAL_INCOME, RuleOperator.BETWEEN, "0", null))))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getFieldErrors()).extracting(error -> error.field())
                            .containsExactly("rules[1].operator", "rules[2].value2");
                });
    }

    @Test
    @DisplayName("List normalisation trims, uppercases and drops empty entries")
    void normalisesValueLists() {
        assertThat(EligibilityRuleValidator.normalizeList(" sc , , Obc ")).isEqualTo("SC,OBC");
        assertThat(EligibilityRuleValidator.normalizeList("")).isEmpty();
        assertThat(EligibilityRuleValidator.normalizeList(null)).isNull();
    }

    private static EligibilityRuleRequest rule(RuleField field, RuleOperator operator,
                                               String value1, String value2) {
        return new EligibilityRuleRequest(field, operator, value1, value2,
                "Configured failure message", 1, true);
    }
}
