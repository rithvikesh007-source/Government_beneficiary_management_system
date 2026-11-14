package com.gsbms.dto.application;

import jakarta.validation.constraints.Size;

/** Optional reason recorded on the timeline when an applicant withdraws. */
public record WithdrawApplicationRequest(
        @Size(max = 1000, message = "The reason cannot exceed 1000 characters.")
        String reason
) {
}