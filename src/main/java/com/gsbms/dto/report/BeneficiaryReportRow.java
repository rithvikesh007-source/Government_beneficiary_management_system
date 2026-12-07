package com.gsbms.dto.report;

import com.gsbms.domain.enums.BeneficiaryCategory;
import com.gsbms.domain.enums.BeneficiaryStatus;
import java.math.BigDecimal;
import java.time.Instant;

/** One row in the beneficiary register report. */
public record BeneficiaryReportRow(
        Long id,
        String beneficiaryCode,
        String fullName,
        String district,
        String state,
        BeneficiaryCategory category,
        BeneficiaryStatus status,
        BigDecimal annualIncome,
        Instant registeredAt
) {
}
