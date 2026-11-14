package com.gsbms.dto.application;

import com.gsbms.domain.enums.ReviewDecision;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Review decision recorded by the assigned scheme officer. */
public record DecisionRequest(
        @NotNull(message = "Select a review decision.")
        ReviewDecision decision,
        @Size(max = 1000, message = "The remarks cannot exceed 1000 characters.")
        String remarks
) {
}