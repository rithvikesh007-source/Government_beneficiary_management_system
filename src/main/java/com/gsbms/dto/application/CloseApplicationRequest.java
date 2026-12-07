package com.gsbms.dto.application;

import jakarta.validation.constraints.Size;

/** Optional reason recorded when an administrator closes a finished application. */
public record CloseApplicationRequest(
        @Size(max = 1000, message = "The closure reason must be at most 1000 characters.")
        String reason
) {
}
