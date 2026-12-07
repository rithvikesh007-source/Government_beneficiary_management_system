package com.gsbms.integration;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Verifies that page-level role protection is enforced by the security filter
 * chain, not by JavaScript. Unauthorised page requests are redirected to the
 * shared 403 page before any page content is served.
 */
@SpringBootTest(properties = {
        "app.page-access.enabled=true",
        "spring.datasource.url=jdbc:h2:mem:gsbms_pages;MODE=MySQL;"
                + "DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PageAccessSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("An administrator can open the user-management page")
    @WithMockUser(roles = "ADMINISTRATOR")
    void administratorCanOpenAdminPage() throws Exception {
        mockMvc.perform(get("/pages/admin/users.html")).andExpect(status().isOk());
    }

    @Test
    @DisplayName("A beneficiary is redirected away from an administrator page")
    @WithMockUser(roles = "BENEFICIARY")
    void beneficiaryCannotOpenAdminPage() throws Exception {
        mockMvc.perform(get("/pages/admin/users.html"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/pages/shared/403.html"));
    }

    @Test
    @DisplayName("An administrator is redirected away from a beneficiary-only page")
    @WithMockUser(roles = "ADMINISTRATOR")
    void administratorCannotOpenBeneficiaryPage() throws Exception {
        mockMvc.perform(get("/pages/beneficiary/home.html"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/pages/shared/403.html"));
    }

    @Test
    @DisplayName("Any signed-in role can open the scheme catalogue")
    @WithMockUser(roles = "BENEFICIARY")
    void beneficiaryCanOpenSchemeCatalogue() throws Exception {
        mockMvc.perform(get("/pages/shared/schemes.html")).andExpect(status().isOk());
    }

    @Test
    @DisplayName("A beneficiary can open the self-service profile page")
    @WithMockUser(roles = "BENEFICIARY")
    void beneficiaryCanOpenProfilePage() throws Exception {
        mockMvc.perform(get("/pages/beneficiary/profile.html")).andExpect(status().isOk());
    }

    @Test
    @DisplayName("Any signed-in role can open the shared application workspace")
    @WithMockUser(roles = "VERIFIER")
    void verifierCanOpenApplicationsPage() throws Exception {
        mockMvc.perform(get("/pages/shared/applications.html")).andExpect(status().isOk());
    }

    @Test
    @DisplayName("A data entry operator can open the shared beneficiary directory")
    @WithMockUser(roles = "DATA_ENTRY_OPERATOR")
    void deoCanOpenBeneficiaryDirectory() throws Exception {
        mockMvc.perform(get("/pages/shared/beneficiaries.html")).andExpect(status().isOk());
    }

    @Test
    @DisplayName("Operational staff can open the shared reports page")
    @WithMockUser(roles = "VERIFIER")
    void verifierCanOpenReportsPage() throws Exception {
        mockMvc.perform(get("/pages/shared/reports.html")).andExpect(status().isOk());
    }

    @Test
    @DisplayName("A beneficiary is redirected away from the reports page")
    @WithMockUser(roles = "BENEFICIARY")
    void beneficiaryCannotOpenReportsPage() throws Exception {
        mockMvc.perform(get("/pages/shared/reports.html"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/pages/shared/403.html"));
    }

    @Test
    @DisplayName("Any signed-in role can open their notifications page")
    @WithMockUser(roles = "BENEFICIARY")
    void beneficiaryCanOpenNotificationsPage() throws Exception {
        mockMvc.perform(get("/pages/shared/notifications.html")).andExpect(status().isOk());
    }

    @Test
    @DisplayName("Unauthenticated page requests are sent to the sign-in page")
    void anonymousPageRequestRedirectsToSignIn() throws Exception {
        mockMvc.perform(get("/pages/admin/users.html"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/index.html?session=expired"));
    }
}