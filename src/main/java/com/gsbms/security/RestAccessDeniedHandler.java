package com.gsbms.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.stereotype.Component;

/**
 * Returns a JSON 403 when an authenticated user attempts an action their role
 * does not permit. Page requests are sent to the shared 403 page.
 */
@Component
public class RestAccessDeniedHandler implements AccessDeniedHandler {

    private final ApiResponseWriter responseWriter;

    public RestAccessDeniedHandler(ApiResponseWriter responseWriter) {
        this.responseWriter = responseWriter;
    }

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
                       AccessDeniedException accessDeniedException) throws IOException {
        if (RestAuthenticationEntryPoint.isApiRequest(request)) {
            if (accessDeniedException instanceof CsrfException) {
                responseWriter.writeError(response, HttpStatus.FORBIDDEN, "CSRF_TOKEN_INVALID",
                        "A valid CSRF token is required for this request.", request);
                return;
            }
            responseWriter.writeError(response, HttpStatus.FORBIDDEN, "ACCESS_DENIED",
                    "Your role does not permit this action.", request);
            return;
        }
        response.sendRedirect(request.getContextPath() + "/pages/shared/403.html");
    }
}