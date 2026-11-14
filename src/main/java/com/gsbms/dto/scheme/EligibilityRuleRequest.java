package com.gsbms.dto.scheme;

import com.gsbms.domain.enums.RuleField;
import com.gsbms.domain.enums.RuleOperator;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** A single rule supplied when replacing a scheme's rule set. */
public record EligibilityRuleRequest(
        @NotNull(message = "Rule field is required.")
        RuleField fieldCode,

        @NotNull(message = "Rule operator is required.")
        RuleOperator operator,

        @NotBlank(message = "Rule value is required.")
        @Size(max = 100, message = "Rule value must be at most 100 characters.")
        String value1,

        @Size(max = 100, message = "Second rule value must be at most 100 characters.")
        String value2,

        @NotBlank(message = "Failure message is required.")
        @Size(max = 255, message = "Failure message must be at most 255 characters.")
        String failureMessage,

        @Min(value = 1, message = "Display order starts at 1.")
        int displayOrder,

        boolean active
) {
}