package com.gsbms.dto.user;

/**
 * Returned only when the server generated a temporary password. The value is
 * shown once to the administrator and never stored in plain text.
 */
public record TemporaryPasswordResponse(
        Long userId,
        String temporaryPassword,
        boolean mustChangePassword
) {
}