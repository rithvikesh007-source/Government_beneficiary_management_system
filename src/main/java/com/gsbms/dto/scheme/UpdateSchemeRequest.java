package com.gsbms.dto.scheme;

import com.gsbms.domain.enums.BenefitType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

/** Officer or administrator update of scheme catalogue and benefit fields. */
public record UpdateSchemeRequest(
        @NotBlank(message = "Scheme name is required.")
        @Size(max = 150, message = "Scheme name must be at most 150 characters.")
        String name,

        @NotBlank(message = "Description is required.")
        String description,

        @NotBlank(message = "Eligibility criteria text is required.")
        String eligibilityCriteria,

        @NotBlank(message = "Benefit details are required.")
        String benefitDetails,

        @NotNull(message = "Benefit type is required.")
        BenefitType benefitType,

        @DecimalMin(value = "0.0", message = "Benefit amount cannot be negative.")
        @Digits(integer = 12, fraction = 2, message = "Benefit amount may have at most 2 decimals.")
        BigDecimal defaultBenefitAmount,

        boolean allowsInstallments,

        @Min(value = 1, message = "At least one instalment is required.")
        @Max(value = 24, message = "At most 24 instalments are supported.")
        int maxInstallments,

        LocalDate applicationOpenFrom,
        LocalDate applicationOpenTo
) {
}