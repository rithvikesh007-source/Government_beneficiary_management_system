package com.gsbms.dto.disbursement;

import com.gsbms.domain.enums.BenefitType;
import com.gsbms.domain.enums.PaymentStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/** One recorded disbursement instalment. */
public record DisbursementResponse(
        Long id,
        Long applicationId,
        String applicationNo,
        int installmentNo,
        BenefitType benefitType,
        BigDecimal amount,
        LocalDate disbursementDate,
        PaymentStatus paymentStatus,
        String paymentReference,
        String remarks,
        Long recordedById,
        String recordedByName,
        Instant recordedAt,
        Instant updatedAt
) {
}
