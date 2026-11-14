package com.gsbms.dto.user;

import com.gsbms.domain.enums.UserStatus;
import java.time.Instant;
import java.util.Set;

/** Compact row returned by the administrator's user directory. */
public record UserSummaryResponse(
        Long id,
        String username,
        String fullName,
        String email,
        String phone,
        UserStatus status,
        Set<String> roles,
        boolean mustChangePassword,
        Instant lastLoginAt,
        Instant createdAt
) {
}