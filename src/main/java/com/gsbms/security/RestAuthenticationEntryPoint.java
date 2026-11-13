package com.gsbms.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

/**
 * Returns a JSON 401 for API calls and redirects browser page requests to the
 * sign-in page. Never leaks stack traces or security internals.
 */
@Component
public class RestAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private final ApiResponseWriter responseWriter;

    public RestAuthenticationEntryPoint(ApiResponseWriter responseWriter) {
        this.responseWriter = responseWriter;
    }

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
                         AuthenticationException authException) throws IOException {
        if (isApiRequest(request)) {
            responseWriter.writeError(response, HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED",
                    "Authentication is required to access this resource.", request);
            return;
        }
        response.sendRedirect(request.getContextPath() + "/index.html?session=expired");
    }

    static boolean isApiRequest(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String context = request.getContextPath();
        String path = context.isEmpty() ? uri : uri.substring(context.length());
        return path.startsWith("/api/");
    }
}