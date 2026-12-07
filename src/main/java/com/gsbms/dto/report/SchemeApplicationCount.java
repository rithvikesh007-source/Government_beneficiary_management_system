package com.gsbms.dto.report;

import com.gsbms.domain.enums.ApplicationStatus;

/** Per-scheme, per-status application count used in the scheme report. */
public record SchemeApplicationCount(
        Long schemeId,
        String schemeName,
        ApplicationStatus status,
        long total
) {
}
