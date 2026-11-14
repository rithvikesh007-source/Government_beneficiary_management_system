package com.gsbms.dto.application;

import jakarta.validation.constraints.NotNull;

/**
 * Starts a draft application. A beneficiary always applies for their own
 * linked record and must not supply {@code beneficiaryId}; a Data Entry
 * Operator supplies the citizen on whose behalf the draft is entered.
 */
public record CreateApplicationRequest(
        @NotNull(message = "Select a scheme.")
        Long schemeId,
        Long beneficiaryId
) {
}