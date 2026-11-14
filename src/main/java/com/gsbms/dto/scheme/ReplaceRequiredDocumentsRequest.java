package com.gsbms.dto.scheme;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;

/** Replacement required-document set; an empty list clears requirements. */
public record ReplaceRequiredDocumentsRequest(
        @NotNull(message = "A document list is required.")
        List<@Valid RequiredDocumentRequest> documents
) {
}