package com.gsbms.dto.application;

import com.gsbms.domain.enums.ApplicationAction;
import com.gsbms.domain.enums.ApplicationStatus;
import com.gsbms.domain.enums.RoleCode;
import java.time.Instant;

/** One append-only timeline entry. */
public record ApplicationHistoryResponse(
        Long id,
        ApplicationStatus fromStatus,
        ApplicationStatus toStatus,
        ApplicationAction action,
        String remarks,
        Long actorId,
        String actorName,
        RoleCode actorRole,
        Instant createdAt
) {
}