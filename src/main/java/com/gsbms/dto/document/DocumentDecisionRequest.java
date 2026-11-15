package com.gsbms.dto.document;

import com.gsbms.domain.enums.DocumentDecision;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Verifier decision for a single current document version. */
public record DocumentDecisionRequest(
        @NotNull(message = "Select a document decision.")
        DocumentDecision decision,
        @Size(max = 1000, message = "The remarks cannot exceed 1000 characters.")
        String remarks
) {
}
