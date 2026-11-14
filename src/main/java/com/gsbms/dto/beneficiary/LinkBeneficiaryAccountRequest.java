package com.gsbms.dto.beneficiary;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Administrator-assisted link between an existing login and a citizen record. */
public record LinkBeneficiaryAccountRequest(
        @NotBlank(message = "Username is required.")
        @Size(max = 50, message = "Username must be at most 50 characters.")
        String username
) {
}