package com.gsbms.dto.application;

import jakarta.validation.constraints.NotNull;

/** Draft-only update of the selected scheme. */
public record UpdateApplicationRequest(
        @NotNull(message = "Select a scheme.")
        Long schemeId
) {
}