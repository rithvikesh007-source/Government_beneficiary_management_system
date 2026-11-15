package com.gsbms.dto.document;

import org.springframework.core.io.Resource;

/** An authorised document download ready to be streamed to the client. */
public record DocumentFile(
        Resource resource,
        String filename,
        String contentType,
        long sizeBytes
) {
}
