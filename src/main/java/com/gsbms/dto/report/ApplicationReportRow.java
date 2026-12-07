package com.gsbms.dto.report;

import com.gsbms.domain.enums.ApplicationStatus;
import com.gsbms.domain.enums.EligibilityResult;
import java.time.Instant;

/** One row in the application register report. */
public record ApplicationReportRow(
        Long id,
        String applicationNo,
        String beneficiaryCode,
        String beneficiaryName,
        String schemeCode,
        String schemeName,
        ApplicationStatus status,
        EligibilityResult eligibilityResult,
        String assignedVerifierName,
        String assignedOfficerName,
        String decisionRemarks,
        Instant submittedAt,
        Instant createdAt
) {
}
