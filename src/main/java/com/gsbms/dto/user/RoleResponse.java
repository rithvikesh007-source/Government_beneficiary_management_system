package com.gsbms.dto.user;

import com.gsbms.domain.enums.RoleCode;

/** Role lookup used by the administrator's role editor. */
public record RoleResponse(
        RoleCode code,
        String name,
        String description
) {
}