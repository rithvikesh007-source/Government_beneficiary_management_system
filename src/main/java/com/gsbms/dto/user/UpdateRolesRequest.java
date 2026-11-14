package com.gsbms.dto.user;

import com.gsbms.domain.enums.RoleCode;
import jakarta.validation.constraints.NotEmpty;
import java.util.Set;

/** Replaces the complete role set for an account. */
public record UpdateRolesRequest(
        @NotEmpty(message = "Select at least one role.")
        Set<RoleCode> roles
) {
}