package com.gsbms.dto.application;

import com.gsbms.domain.enums.BenefitType;
import com.gsbms.domain.enums.SchemeStatus;
import com.gsbms.dto.scheme.RequiredDocumentResponse;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Scheme summary retained with an application, including its document set. */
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
        SchemeStatus status,
        List<RequiredDocumentResponse> requiredDocuments
) {
}