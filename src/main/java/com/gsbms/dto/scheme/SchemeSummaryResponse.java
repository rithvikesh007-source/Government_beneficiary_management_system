package com.gsbms.dto.scheme;

import com.gsbms.domain.enums.BenefitType;
import com.gsbms.domain.enums.SchemeStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/** Scheme catalogue row. */
public record SchemeSummaryResponse(
        Long id,
        String schemeCode,
        String name,
        BenefitType benefitType,
        BigDecimal defaultBenefitAmount,
        boolean allowsInstallments,
        int maxInstallments,
        LocalDate applicationOpenFrom,
        LocalDate applicationOpenTo,
        SchemeStatus status,
        boolean acceptingApplications,
        Instant updatedAt
) {
}