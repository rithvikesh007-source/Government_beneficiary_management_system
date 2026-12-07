package com.gsbms.dto.application;

import com.gsbms.domain.enums.ApplicationStatus;
import com.gsbms.domain.enums.EligibilityResult;
import com.gsbms.dto.disbursement.DisbursementSummaryResponse;
import com.gsbms.dto.document.DocumentResponse;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/** Full application record, snapshots and its audit timeline. */
public record ApplicationDetailResponse(
        Long id,
        String applicationNo,
        ApplicationStatus status,
        EligibilityResult eligibilityResult,
        Instant eligibilityCheckedAt,
        Map<String, Object> eligibilityDetails,
        Instant submittedAt,
        ApplicationBeneficiaryResponse beneficiary,
        ApplicationSchemeResponse scheme,
        Map<String, Object> beneficiarySnapshot,
        StaffRef assignedVerifier,
        StaffRef assignedOfficer,
        StaffRef decidedBy,
        Instant verifiedAt,
        String verificationRemarks,
        Instant reviewedAt,
        String decisionRemarks,
        int correctionCount,
        Instant createdAt,
        Instant updatedAt,
        List<DocumentResponse> documents,
        List<ApplicationHistoryResponse> history,
        DisbursementSummaryResponse disbursement
) {

    /** Minimal reference to a staff actor. */
    public record StaffRef(Long id, String username, String fullName) {
    }
}