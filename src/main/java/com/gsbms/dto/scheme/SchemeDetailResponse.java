package com.gsbms.dto.scheme;

import com.gsbms.domain.enums.BenefitType;
import com.gsbms.domain.enums.SchemeStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Complete scheme record with its configured rule and document sets. */
public record SchemeDetailResponse(
        Long id,
        String schemeCode,
        String name,
        String description,
        String eligibilityCriteria,
        String benefitDetails,
        BenefitType benefitType,
        BigDecimal defaultBenefitAmount,
        boolean allowsInstallments,
        int maxInstallments,
        LocalDate applicationOpenFrom,
        LocalDate applicationOpenTo,
        SchemeStatus status,
        boolean acceptingApplications,
        String createdByName,
        Instant createdAt,
        Instant updatedAt,
        List<EligibilityRuleResponse> eligibilityRules,
        List<RequiredDocumentResponse> requiredDocuments
) {
}