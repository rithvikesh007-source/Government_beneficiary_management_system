package com.gsbms.dto.scheme;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;

/** Replacement rule set; an empty list clears all conditions. */
public record ReplaceEligibilityRulesRequest(
        @NotNull(message = "A rule list is required.")
        List<@Valid EligibilityRuleRequest> rules
) {
}