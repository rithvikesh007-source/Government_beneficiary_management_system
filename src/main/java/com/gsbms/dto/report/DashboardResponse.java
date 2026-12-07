package com.gsbms.dto.report;

import com.gsbms.domain.enums.RoleCode;
import java.time.LocalDate;
import java.util.List;

/**
 * Role-shaped dashboard payload.
 *
 * <p>{@code system} is populated only for roles that are allowed to see
 * organisation-wide totals. {@code personal} is populated only for a
 * beneficiary. Every other role receives the queue counters relevant to its
 * own work. A beneficiary never receives organisation-wide figures.</p>
 */
public record DashboardResponse(
        String scope,
        RoleCode primaryRole,
        LocalDate reportDate,
        DashboardSummary system,
        PersonalDashboard personal,
        List<QueueCount> queues
) {
}
