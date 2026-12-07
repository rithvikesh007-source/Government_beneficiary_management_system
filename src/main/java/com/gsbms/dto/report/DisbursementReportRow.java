package com.gsbms.dto.report;

import com.gsbms.domain.enums.BenefitType;
import com.gsbms.domain.enums.PaymentStatus;
import java.math.BigDecimal;
import java.time.LocalDate;

/** One instalment row in the disbursement register report. */
public record DisbursementReportRow(
        Long id,
        String applicationNo,
        String beneficiaryCode,
        String beneficiaryName,
        String schemeName,
        int installmentNo,
        BenefitType benefitType,
        BigDecimal amount,
        LocalDate disbursementDate,
        PaymentStatus paymentStatus,
        String paymentReference,
        String recordedByName
) {
}
