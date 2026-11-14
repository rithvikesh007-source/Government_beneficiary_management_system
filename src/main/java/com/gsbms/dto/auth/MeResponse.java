package com.gsbms.dto.auth;

import com.gsbms.domain.enums.UserStatus;
import java.time.Instant;
import java.util.Set;

/** Current session identity plus the profile link used by the application shell. */
public record MeResponse(
        Long id,
        String username,
        String email,
        String fullName,
        String phone,
        UserStatus status,
        Set<String> roles,
        boolean mustChangePassword,
        Instant lastLoginAt,
        Long beneficiaryId,
        String beneficiaryCode
) {
}