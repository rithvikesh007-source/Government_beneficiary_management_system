package com.gsbms.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gsbms.dto.common.ApiError;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;

/**
 * Writes the standard {@link ApiError} body from places that run outside the
 * Spring MVC dispatch pipeline (security filters). Uses the application's
 * shared ObjectMapper so timestamps and field naming stay consistent with
 * controller responses.
 */
@Component
public class ApiResponseWriter {

    private final ObjectMapper objectMapper;

    public ApiResponseWriter(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public void writeError(HttpServletResponse response, HttpStatus status, String code,
                           String message, HttpServletRequest request) throws IOException {
        if (response.isCommitted()) {
            return;
        }
        ApiError body = ApiError.of(status.value(), code, message, request.getRequestURI());
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        objectMapper.writeValue(response.getWriter(), body);
    }
}