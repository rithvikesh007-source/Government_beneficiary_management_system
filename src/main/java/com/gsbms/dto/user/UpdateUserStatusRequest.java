package com.gsbms.dto.user;

import com.gsbms.domain.enums.UserStatus;
import jakarta.validation.constraints.NotNull;

/** Administrative activation, deactivation or lock. */
public record UpdateUserStatusRequest(
        @NotNull(message = "Status is required.")
        UserStatus status
) {
}