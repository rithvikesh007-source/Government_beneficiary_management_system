package com.gsbms.dto.application;

import com.gsbms.domain.enums.BeneficiaryCategory;
import com.gsbms.domain.enums.BeneficiaryStatus;
import com.gsbms.domain.enums.Gender;
import java.math.BigDecimal;
import java.time.LocalDate;

/** Applicant identity shown with an application. */
public record ApplicationBeneficiaryResponse(
        Long id,
        String beneficiaryCode,
        String fullName,
        LocalDate dateOfBirth,
        int age,
        Gender gender,
        String phone,
        String email,
        String district,
        String state,
        BeneficiaryCategory category,
        BigDecimal annualIncome,
        BeneficiaryStatus status
) {
}