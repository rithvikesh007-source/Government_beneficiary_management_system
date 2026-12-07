package com.gsbms.dto.report;

import com.gsbms.domain.enums.PaymentStatus;
import java.math.BigDecimal;

/** Disbursement summary grouped by payment status. */
public record DisbursementSummaryRow(
        PaymentStatus paymentStatus,
        long count,
        BigDecimal totalAmount
) {
}
