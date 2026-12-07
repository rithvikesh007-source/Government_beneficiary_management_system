package com.gsbms.dto.report;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Summary statistics for the main dashboard overview. */
public record DashboardSummary(
        long totalBeneficiaries,
        long activeBeneficiaries,
        long totalSchemes,
        long activeSchemes,
        long totalApplications,
        long pendingApplications,
        long approvedApplications,
        long rejectedApplications,
        long pendingDisbursements,
        long completedDisbursements,
        long unreadNotifications,
        BigDecimal totalDisbursedAmount,
        LocalDate reportDate
) {
}
