package com.gsbms.dto.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Self-service password change for the signed-in account. */
public record ChangePasswordRequest(
        @NotBlank(message = "Current password is required.")
        String currentPassword,

        @NotBlank(message = "New password is required.")
        @Size(min = 10, max = 72, message = "New password must be between 10 and 72 characters.")
        String newPassword,

        @NotBlank(message = "Please confirm the new password.")
        String confirmNewPassword
) {
}