package com.gsbms.integration;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * Verifies that the generated OpenAPI document describes the real API and is
 * reachable without a session (development convenience), while every business
 * endpoint still requires authentication.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:gsbms_phase11_openapi;MODE=MySQL;"
                + "DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class OpenApiDocumentationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("The OpenAPI document exposes the title, security schemes and real paths")
    void openApiDocumentIsGenerated() throws Exception {
        MvcResult result = mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.openapi").exists())
                .andExpect(jsonPath("$.info.title").value("GSBMS API"))
                .andExpect(jsonPath("$.info.version").value("0.1.0"))
                .andExpect(jsonPath("$.components.securitySchemes.sessionCookie.type")
                        .value("apiKey"))
                .andExpect(jsonPath("$.components.securitySchemes.sessionCookie.in")
                        .value("cookie"))
                .andExpect(jsonPath("$.components.securitySchemes.csrfToken.name")
                        .value("X-XSRF-TOKEN"))
                .andExpect(jsonPath("$.paths['/api/auth/login'].post").exists())
                .andExpect(jsonPath("$.paths['/api/applications/{id}/decision'].post").exists())
                .andExpect(jsonPath("$.paths['/api/reports/applications/export.csv'].get")
                        .exists())
                .andExpect(jsonPath("$.paths['/api/users/{id}/roles'].put").exists())
                .andReturn();

        String document = result.getResponse().getContentAsString();
        org.assertj.core.api.Assertions.assertThat(document)
                .contains("Government Scheme Beneficiary Management System")
                .doesNotContain("springdoc");
    }

    @Test
    @DisplayName("Swagger UI is served in the development configuration")
    void swaggerUiIsServed() throws Exception {
        mockMvc.perform(get("/swagger-ui/index.html"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/swagger-ui.html"))
                .andExpect(status().is3xxRedirection());
    }

    @Test
    @DisplayName("The documentation being public does not make the API public")
    void businessEndpointsStillRequireAuthentication() throws Exception {
        mockMvc.perform(get("/api/applications"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        mockMvc.perform(get("/api/reports/dashboard"))
                .andExpect(status().isUnauthorized());
    }
}
