package com.gsbms.dto.report;

import com.gsbms.domain.enums.SchemeStatus;
import com.gsbms.domain.enums.BenefitType;
import java.math.BigDecimal;

/** Per-scheme performance row used by the scheme report and CSV export. */
public record SchemeReportRow(
        Long schemeId,
        String schemeCode,
        String schemeName,
        SchemeStatus status,
        BenefitType benefitType,
        long totalApplications,
        long approvedApplications,
        long disbursedApplications,
        BigDecimal disbursedAmount
) {
}
