package com.gsbms.dto.application;

import com.gsbms.domain.enums.ApplicationStatus;
import com.gsbms.domain.enums.EligibilityResult;
import java.time.Instant;

/** Compact application row used by role-scoped work queues. */
public record ApplicationSummaryResponse(
        Long id,
        String applicationNo,
        Long beneficiaryId,
        String beneficiaryCode,
        String beneficiaryName,
        Long schemeId,
        String schemeCode,
        String schemeName,
        ApplicationStatus status,
        EligibilityResult eligibilityResult,
        Long assignedVerifierId,
        String assignedVerifierName,
        Long assignedOfficerId,
        String assignedOfficerName,
        Instant submittedAt,
        Instant createdAt,
        Instant updatedAt
) {
}