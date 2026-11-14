package com.gsbms.dto.application;

import jakarta.validation.constraints.NotNull;

/** Administrator assignment or reassignment of the next stage's officer. */
public record AssignStaffRequest(
        @NotNull(message = "Select a staff member.")
        Long userId
) {
}