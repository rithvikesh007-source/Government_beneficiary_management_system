package com.gsbms.dto.report;

import com.gsbms.domain.enums.ApplicationStatus;

/** One row in the application-status breakdown report. */
public record ApplicationStatusCount(
        ApplicationStatus status,
        long total
) {
}
