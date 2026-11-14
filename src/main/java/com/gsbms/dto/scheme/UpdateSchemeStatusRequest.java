package com.gsbms.dto.scheme;

import com.gsbms.domain.enums.SchemeStatus;
import jakarta.validation.constraints.NotNull;

/** Administrator activation or retirement of a scheme. */
public record UpdateSchemeStatusRequest(
        @NotNull(message = "Status is required.")
        SchemeStatus status
) {
}