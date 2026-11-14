package com.gsbms.dto.scheme;

import com.gsbms.domain.enums.DocumentTypeCode;

/** One required-document configuration row. */
public record RequiredDocumentResponse(
        Long id,
        DocumentTypeCode documentTypeCode,
        String label,
        boolean mandatory,
        int displayOrder
) {
}