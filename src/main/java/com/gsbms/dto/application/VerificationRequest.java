package com.gsbms.dto.application;

import com.gsbms.domain.enums.VerificationOutcome;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Verification decision recorded by the assigned verifier. */
public record VerificationRequest(
        @NotNull(message = "Select a verification outcome.")
        VerificationOutcome outcome,
        @Size(max = 1000, message = "The remarks cannot exceed 1000 characters.")
        String remarks
) {
}