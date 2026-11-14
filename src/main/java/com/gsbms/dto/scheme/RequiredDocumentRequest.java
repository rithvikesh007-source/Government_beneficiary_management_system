package com.gsbms.dto.scheme;

import com.gsbms.domain.enums.DocumentTypeCode;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** A required-document row supplied when replacing a scheme's document set. */
public record RequiredDocumentRequest(
        @NotNull(message = "Document type is required.")
        DocumentTypeCode documentTypeCode,

        @NotBlank(message = "Document label is required.")
        @Size(max = 120, message = "Document label must be at most 120 characters.")
        String label,

        boolean mandatory,

        @Min(value = 1, message = "Display order starts at 1.")
        int displayOrder
) {
}