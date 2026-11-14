package com.gsbms.dto.application;

import com.gsbms.domain.enums.BenefitType;
import com.gsbms.domain.enums.SchemeStatus;
import java.math.BigDecimal;
import java.time.LocalDate;

/** Scheme summary retained with an application. */
public record ApplicationSchemeResponse(
        Long id,
        String schemeCode,
        String name,
        BenefitType benefitType,
        BigDecimal defaultBenefitAmount,
        boolean allowsInstallments,
        int maxInstallments,
        LocalDate applicationOpenFrom,
        LocalDate applicationOpenTo,
        SchemeStatus status
) {
}