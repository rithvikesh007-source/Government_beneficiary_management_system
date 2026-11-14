package com.gsbms.dto.beneficiary;

import com.gsbms.domain.enums.BeneficiaryCategory;
import com.gsbms.domain.enums.BeneficiaryStatus;
import com.gsbms.domain.enums.Gender;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/** Compact beneficiary row used by staff directories and search results. */
public record BeneficiarySummaryResponse(
        Long id,
        String beneficiaryCode,
        String fullName,
        LocalDate dateOfBirth,
        int age,
        Gender gender,
        String phone,
        String district,
        String state,
        BeneficiaryCategory category,
        BigDecimal annualIncome,
        BeneficiaryStatus status,
        Long userAccountId,
        String username,
        Instant registeredAt
) {
}