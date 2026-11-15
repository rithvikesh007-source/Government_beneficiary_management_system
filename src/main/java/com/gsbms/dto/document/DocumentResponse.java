package com.gsbms.dto.document;

import com.gsbms.domain.enums.DocumentStatus;
import com.gsbms.domain.enums.DocumentTypeCode;
import java.time.Instant;

/**
 * One uploaded document version. The stored file is never exposed as a public
 * URL; clients download it through the authorised endpoint identified by
 * {@code id} and the owning {@code applicationId}.
 */
public record DocumentResponse(
        Long id,
        Long applicationId,
        DocumentTypeCode documentTypeCode,
        String label,
        boolean mandatory,
        String originalFilename,
        String contentType,
        long sizeBytes,
        String sha256,
        DocumentStatus status,
        boolean current,
        int versionNo,
        Long uploadedById,
        String uploadedByName,
        Instant uploadedAt,
        Long verifiedById,
        String verifiedByName,
        Instant verifiedAt,
        String verificationRemarks
) {
}
