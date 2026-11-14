package com.gsbms.dto.beneficiary;

import com.gsbms.domain.enums.BeneficiaryStatus;
import jakarta.validation.constraints.NotNull;

/** Administrator activation or deactivation of a citizen record. */
public record UpdateBeneficiaryStatusRequest(
        @NotNull(message = "Status is required.")
        BeneficiaryStatus status
) {
}