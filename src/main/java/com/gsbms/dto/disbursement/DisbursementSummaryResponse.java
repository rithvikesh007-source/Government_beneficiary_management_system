package com.gsbms.dto.disbursement;

import java.math.BigDecimal;
import java.util.List;

/**
 * Aggregate disbursement state for one application, including the recorded
 * instalments. Amounts are derived from the benefit rows, never from client
 * input.
 */
public record DisbursementSummaryResponse(
        Long applicationId,
        boolean entitlementConfigured,
        BigDecimal entitlementAmount,
        BigDecimal scheduledAmount,
        BigDecimal completedAmount,
        BigDecimal partialAmount,
        BigDecimal pendingAmount,
        BigDecimal failedAmount,
        BigDecimal remainingAmount,
        BigDecimal remainingSchedulableAmount,
        boolean allowsInstallments,
        int maxInstallments,
        int installmentCount,
        int nextInstallmentNo,
        boolean canRecord,
        boolean fullyDisbursed,
        String advisoryNote,
        List<DisbursementResponse> records
) {
}
