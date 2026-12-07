package com.gsbms.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAPI/Swagger metadata for the GSBMS HTTP API.
 *
 * <p>The API is session based. Swagger UI can read the generated description,
 * but mutations still require the session cookie plus the CSRF token issued by
 * {@code GET /api/auth/csrf} and echoed in the {@code X-XSRF-TOKEN} header, the
 * same contract the browser frontend uses.</p>
 */
@Configuration
public class OpenApiConfig {

    public static final String SESSION_SCHEME = "sessionCookie";
    public static final String CSRF_SCHEME = "csrfToken";

    @Bean
    public OpenAPI gsbmsOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("GSBMS API")
                        .version("0.1.0")
                        .description("""
                                Government Scheme Beneficiary Management System - academic prototype.

                                All data in the demo environment is fictional. Authentication is a
                                server-side session established by `POST /api/auth/login`. Call
                                `GET /api/auth/csrf` first and send the returned token as the
                                `X-XSRF-TOKEN` header on every POST/PUT/PATCH/DELETE request.

                                Errors use a stable shape: `{ "timestamp", "status", "code",
                                "message", "fieldErrors" }`. Role restrictions are enforced
                                server-side and are independent of the UI."""
                        )
                        .contact(new Contact().name("GSBMS academic project"))
                        .license(new License().name("Academic use only")))
                .components(new Components()
                        .addSecuritySchemes(SESSION_SCHEME, new SecurityScheme()
                                .type(SecurityScheme.Type.APIKEY)
                                .in(SecurityScheme.In.COOKIE)
                                .name("GSBMS_SESSION")
                                .description("Session cookie created by POST /api/auth/login."))
                        .addSecuritySchemes(CSRF_SCHEME, new SecurityScheme()
                                .type(SecurityScheme.Type.APIKEY)
                                .in(SecurityScheme.In.HEADER)
                                .name("X-XSRF-TOKEN")
                                .description("CSRF token from GET /api/auth/csrf.")))
                .addSecurityItem(new SecurityRequirement().addList(SESSION_SCHEME));
    }
}
