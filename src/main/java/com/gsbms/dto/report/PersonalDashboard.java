package com.gsbms.dto.report;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Self-scoped dashboard for a signed-in beneficiary. Every figure is derived
 * from the caller's own beneficiary record and applications only.
 */
public record PersonalDashboard(
        long totalApplications,
        long pendingApplications,
        long approvedApplications,
        long rejectedApplications,
        long draftApplications,
        BigDecimal receivedAmount,
        long unreadNotifications,
        LocalDate reportDate
) {
}
