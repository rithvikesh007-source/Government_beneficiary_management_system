package com.gsbms.dto.common;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.util.List;

/**
 * Uniform error body returned by every failing API call.
 *
 * <pre>
 * {
 *   "timestamp": "2026-11-13T10:15:30Z",
 *   "status": 409,
 *   "code": "INVALID_STATE_TRANSITION",
 *   "message": "Application APP-2026-000012 cannot move from ...",
 *   "path": "/api/applications/12/decision",
 *   "fieldErrors": []
 * }
 * </pre>
 */
@JsonInclude(JsonInclude.Include.NON_EMPTY)
public record ApiError(
        Instant timestamp,
        int status,
        String code,
        String message,
        String path,
        List<FieldErrorDetail> fieldErrors
) {

    public static ApiError of(int status, String code, String message, String path) {
        return new ApiError(Instant.now(), status, code, message, path, List.of());
    }

    public static ApiError of(int status, String code, String message, String path,
                              List<FieldErrorDetail> fieldErrors) {
        return new ApiError(Instant.now(), status, code, message, path, fieldErrors);
    }

    public record FieldErrorDetail(String field, String message) {
    }
}