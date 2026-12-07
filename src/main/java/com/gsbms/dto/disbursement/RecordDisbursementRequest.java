package com.gsbms.dto.disbursement;

import com.gsbms.domain.enums.BenefitType;
import com.gsbms.domain.enums.PaymentStatus;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Records one instalment against an approved application.
 *
 * <p>The instalment number is never accepted from the client; the service
 * derives the next sequential number under an application row lock so two
 * officers cannot allocate the same instalment.</p>
 */
public record RecordDisbursementRequest(
        BenefitType benefitType,

        @NotNull(message = "Disbursement amount is required.")
        @DecimalMin(value = "0.01", message = "Disbursement amount must be greater than zero.")
        @Digits(integer = 12, fraction = 2,
                message = "Disbursement amount may have at most 2 decimal places.")
        BigDecimal amount,

        @NotNull(message = "Disbursement date is required.")
        LocalDate disbursementDate,

        @NotNull(message = "Payment status is required.")
        PaymentStatus paymentStatus,

        @Size(max = 80, message = "Payment reference must be at most 80 characters.")
        String paymentReference,

        @Size(max = 500, message = "Remarks must be at most 500 characters.")
        String remarks
) {
}
