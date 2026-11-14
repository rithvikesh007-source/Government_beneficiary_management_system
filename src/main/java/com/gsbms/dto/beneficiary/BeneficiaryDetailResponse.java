package com.gsbms.dto.beneficiary;

import com.gsbms.domain.enums.BeneficiaryCategory;
import com.gsbms.domain.enums.BeneficiaryStatus;
import com.gsbms.domain.enums.Gender;
import com.gsbms.domain.enums.UserStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/** Complete beneficiary record, including the optional linked login identity. */
public record BeneficiaryDetailResponse(
        Long id,
        String beneficiaryCode,
        String fullName,
        LocalDate dateOfBirth,
        int age,
        Gender gender,
        String phone,
        String email,
        String addressLine,
        String district,
        String state,
        String pincode,
        BigDecimal annualIncome,
        BeneficiaryCategory category,
        String occupation,
        BeneficiaryStatus status,
        Instant registeredAt,
        Long userAccountId,
        String username,
        UserStatus accountStatus,
        Instant accountLastLoginAt,
        String createdByName,
        Instant createdAt,
        Instant updatedAt
) {
}