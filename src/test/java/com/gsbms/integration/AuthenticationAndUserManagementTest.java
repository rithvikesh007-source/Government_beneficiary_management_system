package com.gsbms.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gsbms.domain.enums.BeneficiaryCategory;
import com.gsbms.domain.enums.Gender;
import com.gsbms.domain.enums.RoleCode;
import com.gsbms.domain.enums.SettingValueType;
import com.gsbms.domain.enums.UserStatus;
import com.gsbms.entity.Beneficiary;
import com.gsbms.entity.Role;
import com.gsbms.entity.SystemSetting;
import com.gsbms.entity.UserAccount;
import com.gsbms.repository.AuditEventRepository;
import com.gsbms.repository.BeneficiaryRepository;
import com.gsbms.repository.RoleRepository;
import com.gsbms.repository.SystemSettingRepository;
import com.gsbms.repository.UserAccountRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Year;
import java.time.ZoneOffset;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * End-to-end security tests for Phase 3: session sign-in for all seven roles,
 * CSRF enforcement, account lockout, beneficiary self-registration and the
 * administrator account-management endpoints.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:gsbms_phase3;MODE=MySQL;"
                + "DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthenticationAndUserManagementTest {

    private static final String ADMIN_PASSWORD = "Admin@2026";
    private static final String BENEFICIARY_PASSWORD = "Beneficiary@2026";

    /** Cheap hash for test fixtures; BCrypt matches hashes regardless of cost. */
    private final BCryptPasswordEncoder fixtureEncoder = new BCryptPasswordEncoder(4);

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private UserAccountRepository userAccountRepository;
    @Autowired
    private BeneficiaryRepository beneficiaryRepository;
    @Autowired
    private RoleRepository roleRepository;
    @Autowired
    private AuditEventRepository auditEventRepository;
    @Autowired
    private SystemSettingRepository systemSettingRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private Map<RoleCode, Role> roles;
    private UserAccount admin;
    private UserAccount beneficiaryUser;
    private Beneficiary beneficiary;
    private UserAccount officer;
    private UserAccount verifier;
    private UserAccount disbursementOfficer;
    private UserAccount reportOfficer;
    private UserAccount dataEntryOperator;

    @BeforeEach
    void setUp() {
        auditEventRepository.deleteAll();
        beneficiaryRepository.deleteAll();
        userAccountRepository.deleteAll();
        roleRepository.deleteAll();
        systemSettingRepository.deleteAll();

        roles = new EnumMap<>(RoleCode.class);
        for (RoleCode code : RoleCode.values()) {
            roles.put(code, roleRepository.save(new Role(code, displayName(code), code.name())));
        }

        admin = createUser("admin.phase3", ADMIN_PASSWORD, "Phase Three Admin",
                "admin.phase3@example.test", RoleCode.ADMINISTRATOR);
        beneficiaryUser = createUser("beneficiary.phase3", BENEFICIARY_PASSWORD,
                "Phase Three Beneficiary", "beneficiary.phase3@example.test", RoleCode.BENEFICIARY);
        beneficiary = createBeneficiary(beneficiaryUser);
        officer = createUser("officer.phase3", "Officer@2026", "Phase Three Officer",
                "officer.phase3@example.test", RoleCode.SCHEME_OFFICER);
        verifier = createUser("verifier.phase3", "Verifier@2026", "Phase Three Verifier",
                "verifier.phase3@example.test", RoleCode.VERIFIER);
        disbursementOfficer = createUser("disbursement.phase3", "Disburse@2026",
                "Phase Three Disbursement", "disbursement.phase3@example.test",
                RoleCode.DISBURSEMENT_OFFICER);
        reportOfficer = createUser("reports.phase3", "Reports@2026", "Phase Three Reports",
                "reports.phase3@example.test", RoleCode.REPORT_OFFICER);
        dataEntryOperator = createUser("deo.phase3", "Deo@2026", "Phase Three Data Entry",
                "deo.phase3@example.test", RoleCode.DATA_ENTRY_OPERATOR);
    }

    @Test
    @DisplayName("Every one of the seven roles can sign in and sees its own role")
    void everyRoleCanSignIn() throws Exception {
        Map<String, RoleCode> accounts = new LinkedHashMap<>();
        accounts.put(admin.getUsername(), RoleCode.ADMINISTRATOR);
        accounts.put(dataEntryOperator.getUsername(), RoleCode.DATA_ENTRY_OPERATOR);
        accounts.put(verifier.getUsername(), RoleCode.VERIFIER);
        accounts.put(officer.getUsername(), RoleCode.SCHEME_OFFICER);
        accounts.put(disbursementOfficer.getUsername(), RoleCode.DISBURSEMENT_OFFICER);
        accounts.put(reportOfficer.getUsername(), RoleCode.REPORT_OFFICER);
        accounts.put(beneficiaryUser.getUsername(), RoleCode.BENEFICIARY);

        Map<String, String> passwords = Map.of(
                admin.getUsername(), ADMIN_PASSWORD,
                dataEntryOperator.getUsername(), "Deo@2026",
                verifier.getUsername(), "Verifier@2026",
                officer.getUsername(), "Officer@2026",
                disbursementOfficer.getUsername(), "Disburse@2026",
                reportOfficer.getUsername(), "Reports@2026",
                beneficiaryUser.getUsername(), BENEFICIARY_PASSWORD);

        for (Map.Entry<String, RoleCode> entry : accounts.entrySet()) {
            MockHttpSession session = login(entry.getKey(), passwords.get(entry.getKey()));
            mockMvc.perform(get("/api/auth/me").session(session))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.username").value(entry.getKey()))
                    .andExpect(jsonPath("$.roles[0]").value(entry.getValue().name()));
        }
    }

    @Test
    @DisplayName("Bad credentials are rejected and repeated failures lock the account")
    void repeatedFailuresLockTheAccount() throws Exception {
        systemSetting("security.max.failed.logins", "3");
        systemSetting("security.lock.duration.minutes", "15");

        for (int attempt = 1; attempt <= 3; attempt++) {
            mockMvc.perform(post("/api/auth/login")
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json(Map.of("username", admin.getUsername(),
                                    "password", "WrongPass@2026"))))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("AUTHENTICATION_FAILED"));
        }

        UserAccount locked = userAccountRepository.findById(admin.getId()).orElseThrow();
        assertThat(locked.getLockedUntil()).isNotNull();

        mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", admin.getUsername(),
                                "password", ADMIN_PASSWORD))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Inactive accounts cannot sign in")
    void inactiveAccountCannotSignIn() throws Exception {
        beneficiaryUser.setStatus(UserStatus.INACTIVE);
        userAccountRepository.save(beneficiaryUser);

        mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", beneficiaryUser.getUsername(),
                                "password", BENEFICIARY_PASSWORD))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_FAILED"));
    }

    @Test
    @DisplayName("CSRF is required for sign-in and logout, and logout invalidates the session")
    void csrfAndLogoutAreEnforced() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", admin.getUsername(),
                                "password", ADMIN_PASSWORD))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CSRF_TOKEN_INVALID"));

        MockHttpSession session = login(admin.getUsername(), ADMIN_PASSWORD);
        mockMvc.perform(post("/api/auth/logout").session(session))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CSRF_TOKEN_INVALID"));

        mockMvc.perform(post("/api/auth/logout").session(session).with(csrf()))
                .andExpect(status().isNoContent());
        assertThat(session.isInvalid()).isTrue();
    }

    @Test
    @DisplayName("API and application-shell requests require authentication")
    void unauthenticatedRequestsAreRejected() throws Exception {
        mockMvc.perform(get("/api/users"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        mockMvc.perform(get("/app.html"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/index.html?session=expired"));
    }

    @Test
    @DisplayName("A beneficiary cannot reach administrator endpoints")
    void nonAdministratorCannotManageUsers() throws Exception {
        MockHttpSession session = login(beneficiaryUser.getUsername(), BENEFICIARY_PASSWORD);

        mockMvc.perform(get("/api/users").session(session))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
        mockMvc.perform(post("/api/users").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", "blocked.user", "email",
                                "blocked@example.test", "fullName", "Blocked User",
                                "roles", java.util.List.of("VERIFIER")))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }

    @Test
    @DisplayName("Administrator can create, list, update, re-role, deactivate and reset a staff account")
    void administratorManagesStaffAccounts() throws Exception {
        MockHttpSession session = login(admin.getUsername(), ADMIN_PASSWORD);

        MvcResult created = mockMvc.perform(post("/api/users").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "username", "new.verifier",
                                "email", "new.verifier@example.test",
                                "fullName", "New Verifier",
                                "phone", "9000000123",
                                "roles", java.util.List.of("VERIFIER")))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.temporaryPassword").isNotEmpty())
                .andExpect(jsonPath("$.user.roles[0]").value("VERIFIER"))
                .andExpect(jsonPath("$.user.mustChangePassword").value(true))
                .andReturn();

        long newUserId = objectMapper.readTree(created.getResponse().getContentAsString())
                .path("user").path("id").asLong();
        String temporaryPassword = objectMapper.readTree(created.getResponse().getContentAsString())
                .path("temporaryPassword").asText();

        UserAccount createdAccount = userAccountRepository.findById(newUserId).orElseThrow();
        assertThat(passwordEncoder.matches(temporaryPassword, createdAccount.getPasswordHash())).isTrue();

        mockMvc.perform(get("/api/users").session(session)
                        .param("search", "new.verifier")
                        .param("role", "VERIFIER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].username").value("new.verifier"));

        mockMvc.perform(put("/api/users/" + newUserId).session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("fullName", "Renamed Verifier",
                                "email", "renamed.verifier@example.test",
                                "phone", "9000000124"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Renamed Verifier"))
                .andExpect(jsonPath("$.email").value("renamed.verifier@example.test"));

        mockMvc.perform(put("/api/users/" + newUserId + "/roles").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("roles", java.util.List.of("VERIFIER", "SCHEME_OFFICER")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roles.length()").value(2));

        mockMvc.perform(patch("/api/users/" + newUserId + "/status").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("status", "INACTIVE"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("INACTIVE"));

        MvcResult reset = mockMvc.perform(post("/api/users/" + newUserId + "/reset-password")
                        .session(session).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mustChangePassword").value(true))
                .andReturn();
        String resetPassword = objectMapper.readTree(reset.getResponse().getContentAsString())
                .path("temporaryPassword").asText();
        assertThat(resetPassword).isNotBlank();
        UserAccount afterReset = userAccountRepository.findById(newUserId).orElseThrow();
        assertThat(passwordEncoder.matches(resetPassword, afterReset.getPasswordHash())).isTrue();
    }

    @Test
    @DisplayName("An administrator cannot change their own status, roles or password by admin reset")
    void administratorCannotLockThemselvesOut() throws Exception {
        MockHttpSession session = login(admin.getUsername(), ADMIN_PASSWORD);

        mockMvc.perform(patch("/api/users/" + admin.getId() + "/status").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("status", "INACTIVE"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SELF_STATUS_CHANGE_FORBIDDEN"));

        mockMvc.perform(put("/api/users/" + admin.getId() + "/roles").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("roles", java.util.List.of("REPORT_OFFICER")))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SELF_ROLE_CHANGE_FORBIDDEN"));

        mockMvc.perform(post("/api/users/" + admin.getId() + "/reset-password")
                        .session(session).with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SELF_PASSWORD_RESET_FORBIDDEN"));
    }

    @Test
    @DisplayName("Role edits preserve the beneficiary link and reject staff beneficiary roles")
    void roleEditsRespectBeneficiaryLink() throws Exception {
        MockHttpSession session = login(admin.getUsername(), ADMIN_PASSWORD);

        mockMvc.perform(put("/api/users/" + beneficiaryUser.getId() + "/roles")
                        .session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("roles", java.util.List.of("VERIFIER")))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BENEFICIARY_ROLE_REQUIRED"));

        mockMvc.perform(put("/api/users/" + officer.getId() + "/roles")
                        .session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("roles", java.util.List.of("BENEFICIARY")))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BENEFICIARY_ROLE_RESTRICTED"));

        mockMvc.perform(post("/api/users").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", "bad.beneficiary",
                                "email", "bad.beneficiary@example.test",
                                "fullName", "Bad Beneficiary",
                                "roles", java.util.List.of("BENEFICIARY")))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BENEFICIARY_ROLE_RESTRICTED"));
    }

    @Test
    @DisplayName("Role lookup returns the seven fixed roles")
    void roleLookupReturnsSevenRoles() throws Exception {
        MockHttpSession session = login(admin.getUsername(), ADMIN_PASSWORD);
        mockMvc.perform(get("/api/roles").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(7));
    }

    @Test
    @DisplayName("Public registration creates a linked beneficiary and rejects duplicates and weak passwords")
    void publicRegistrationWorks() throws Exception {
        Map<String, Object> payload = registrationPayload("self.registered", "self.registered@example.test",
                "Secure@2026");

        MvcResult result = mockMvc.perform(post("/api/auth/register").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(payload)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.roles[0]").value("BENEFICIARY"))
                .andExpect(jsonPath("$.beneficiaryCode").isNotEmpty())
                .andReturn();

        MockHttpSession session = (MockHttpSession) result.getRequest().getSession(false);
        assertThat(session).isNotNull();
        mockMvc.perform(get("/api/auth/me").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("self.registered"));

        String expectedPrefix = "BEN-" + Year.now(ZoneOffset.UTC).getValue() + "-";
        Beneficiary registered = beneficiaryRepository
                .findByBeneficiaryCode(objectMapper.readTree(result.getResponse().getContentAsString())
                        .path("beneficiaryCode").asText())
                .orElseThrow();
        assertThat(registered.getBeneficiaryCode()).startsWith(expectedPrefix);
        Beneficiary registeredWithAccount = beneficiaryRepository
                .findWithAccountById(registered.getId()).orElseThrow();
        assertThat(registeredWithAccount.getUserAccount().getUsername()).isEqualTo("self.registered");

        mockMvc.perform(post("/api/auth/register").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(registrationPayload("self.registered",
                                "another@example.test", "Secure@2026"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("USERNAME_TAKEN"));

        mockMvc.perform(post("/api/auth/register").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(registrationPayload("weak.password", "weak@example.test", "short"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("password"));
    }

    @Test
    @DisplayName("Self-registration can be disabled by an administrator setting")
    void registrationCanBeDisabled() throws Exception {
        systemSetting("auth.self-registration-enabled", "false");

        mockMvc.perform(post("/api/auth/register").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(registrationPayload("closed.registration",
                                "closed@example.test", "Secure@2026"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("REGISTRATION_DISABLED"));
    }

    @Test
    @DisplayName("Changing a password requires the current password and the full policy")
    void changePasswordEnforcesCurrentPasswordAndPolicy() throws Exception {
        MockHttpSession session = login(beneficiaryUser.getUsername(), BENEFICIARY_PASSWORD);

        mockMvc.perform(post("/api/auth/change-password").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("currentPassword", "Wrong@2026",
                                "newPassword", "Changed@2026",
                                "confirmNewPassword", "Changed@2026"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("CURRENT_PASSWORD_INVALID"));

        mockMvc.perform(post("/api/auth/change-password").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("currentPassword", BENEFICIARY_PASSWORD,
                                "newPassword", "short",
                                "confirmNewPassword", "short"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        mockMvc.perform(post("/api/auth/change-password").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("currentPassword", BENEFICIARY_PASSWORD,
                                "newPassword", "Changed@2026",
                                "confirmNewPassword", "Changed@2026"))))
                .andExpect(status().isNoContent());

        mockMvc.perform(post("/api/auth/login").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", beneficiaryUser.getUsername(),
                                "password", BENEFICIARY_PASSWORD))))
                .andExpect(status().isUnauthorized());

        login(beneficiaryUser.getUsername(), "Changed@2026");
    }

    private MockHttpSession login(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", username, "password", password))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value(username))
                .andReturn();
        MockHttpSession session = (MockHttpSession) result.getRequest().getSession(false);
        assertThat(session).isNotNull();
        return session;
    }

    private UserAccount createUser(String username, String password, String fullName, String email,
                                   RoleCode role) {
        UserAccount account = new UserAccount(username, email,
                fixtureEncoder.encode(password), fullName);
        account.addRole(roles.get(role));
        account.setPasswordChangedAt(Instant.now());
        return userAccountRepository.save(account);
    }

    private Beneficiary createBeneficiary(UserAccount account) {
        Beneficiary record = new Beneficiary("BEN-PHASE3-0001", account.getFullName(),
                LocalDate.of(1994, 3, 12));
        record.setGender(Gender.FEMALE);
        record.setPhone("9000000101");
        record.setEmail(account.getEmail());
        record.setAddressLine("12 Test Lane");
        record.setDistrict("Chennai");
        record.setState("Tamil Nadu");
        record.setPincode("600001");
        record.setAnnualIncome(new BigDecimal("180000.00"));
        record.setCategory(BeneficiaryCategory.OBC);
        record.setOccupation("Tailor");
        record.setUserAccount(account);
        record.setCreatedBy(admin);
        return beneficiaryRepository.save(record);
    }

    private Map<String, Object> registrationPayload(String username, String email, String password) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("username", username);
        payload.put("email", email);
        payload.put("password", password);
        payload.put("confirmPassword", password);
        payload.put("fullName", "Self Registered Person");
        payload.put("dateOfBirth", "1994-03-12");
        payload.put("gender", "FEMALE");
        payload.put("phone", "9000000199");
        payload.put("addressLine", "9 Registration Road");
        payload.put("district", "Madurai");
        payload.put("state", "Tamil Nadu");
        payload.put("pincode", "625001");
        payload.put("annualIncome", "180000.00");
        payload.put("category", "OBC");
        payload.put("occupation", "Tailor");
        return payload;
    }

    private void systemSetting(String key, String value) {
        SystemSetting setting = systemSettingRepository.findById(key)
                .orElseGet(() -> new SystemSetting(key, value, SettingValueType.INT, "Test setting"));
        setting.setSettingValue(value);
        systemSettingRepository.save(setting);
    }

    private String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }

    private static String displayName(RoleCode code) {
        return switch (code) {
            case BENEFICIARY -> "Beneficiary";
            case DATA_ENTRY_OPERATOR -> "Data Entry Operator";
            case VERIFIER -> "Verifier";
            case SCHEME_OFFICER -> "Scheme Officer";
            case DISBURSEMENT_OFFICER -> "Disbursement Officer";
            case REPORT_OFFICER -> "Report Officer";
            case ADMINISTRATOR -> "Administrator";
        };
    }
}