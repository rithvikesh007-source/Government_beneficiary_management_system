package com.gsbms.dto.user;

import com.gsbms.domain.enums.UserStatus;
import java.time.Instant;
import java.util.Set;

/** Full administrator view of an account, including its beneficiary link. */
public record UserDetailResponse(
        Long id,
        String username,
        String fullName,
        String email,
        String phone,
        UserStatus status,
        Set<String> roles,
        boolean mustChangePassword,
        int failedLoginAttempts,
        Instant lockedUntil,
        Instant lastLoginAt,
        Instant passwordChangedAt,
        Instant createdAt,
        Instant updatedAt,
        Long beneficiaryId,
        String beneficiaryCode
) {
}