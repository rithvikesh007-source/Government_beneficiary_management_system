package com.gsbms.dto.application;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Administrator cancellation with a mandatory, recorded reason. */
public record CancelApplicationRequest(
        @NotBlank(message = "A cancellation reason is required.")
        @Size(min = 10, max = 1000,
                message = "The cancellation reason must be between 10 and 1000 characters.")
        String reason
) {
}