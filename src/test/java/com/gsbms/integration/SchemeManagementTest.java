package com.gsbms.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gsbms.domain.enums.AuditAction;
import com.gsbms.domain.enums.BenefitType;
import com.gsbms.domain.enums.DocumentTypeCode;
import com.gsbms.domain.enums.RoleCode;
import com.gsbms.domain.enums.RuleField;
import com.gsbms.domain.enums.RuleOperator;
import com.gsbms.domain.enums.SchemeStatus;
import com.gsbms.entity.Role;
import com.gsbms.entity.Scheme;
import com.gsbms.entity.SchemeEligibilityRule;
import com.gsbms.entity.SchemeRequiredDocument;
import com.gsbms.entity.UserAccount;
import com.gsbms.repository.AuditEventRepository;
import com.gsbms.repository.RoleRepository;
import com.gsbms.repository.SchemeRepository;
import com.gsbms.repository.UserAccountRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * Phase 5 integration tests: scheme catalogue visibility, configuration role
 * gates, installment and date validation, rule compatibility, document
 * uniqueness, status control and audit coverage.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:gsbms_phase5;MODE=MySQL;"
                + "DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SchemeManagementTest {

    private final BCryptPasswordEncoder fixtureEncoder = new BCryptPasswordEncoder(4);

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private UserAccountRepository userAccountRepository;
    @Autowired
    private RoleRepository roleRepository;
    @Autowired
    private SchemeRepository schemeRepository;
    @Autowired
    private AuditEventRepository auditEventRepository;

    private Map<RoleCode, Role> roles;
    private UserAccount admin;
    private UserAccount officer;
    private UserAccount deo;
    private UserAccount verifier;
    private UserAccount reports;
    private UserAccount beneficiaryUser;
    private Scheme activeScheme;
    private Scheme draftScheme;

    @BeforeEach
    void setUp() {
        auditEventRepository.deleteAll();
        schemeRepository.deleteAll();
        userAccountRepository.deleteAll();
        roleRepository.deleteAll();

        roles = new EnumMap<>(RoleCode.class);
        for (RoleCode code : RoleCode.values()) {
            roles.put(code, roleRepository.save(new Role(code, code.name(), code.name())));
        }

        admin = createUser("sch.admin", "Admin@2026", "Scheme Admin", RoleCode.ADMINISTRATOR);
        officer = createUser("sch.officer", "Officer@2026", "Scheme Officer", RoleCode.SCHEME_OFFICER);
        deo = createUser("sch.deo", "Deo@2026", "Scheme Data Entry", RoleCode.DATA_ENTRY_OPERATOR);
        verifier = createUser("sch.verifier", "Verifier@2026", "Scheme Verifier", RoleCode.VERIFIER);
        reports = createUser("sch.reports", "Reports@2026", "Scheme Reports", RoleCode.REPORT_OFFICER);
        beneficiaryUser = createUser("sch.citizen", "Beneficiary@2026", "Scheme Citizen",
                RoleCode.BENEFICIARY);

        activeScheme = createScheme("SCH-2026-9001", "Active Test Scheme", SchemeStatus.ACTIVE);
        activeScheme.addEligibilityRule(new SchemeEligibilityRule(RuleField.AGE,
                RuleOperator.BETWEEN, "18", "60", "Age must be between 18 and 60.", 1));
        activeScheme.addEligibilityRule(new SchemeEligibilityRule(RuleField.STATE,
                RuleOperator.IN, "TAMIL NADU,KERALA", null, "State must be TN or Kerala.", 2));
        activeScheme.addRequiredDocument(new SchemeRequiredDocument(
                DocumentTypeCode.IDENTITY_PROOF, "Photo identity", true, 1));
        activeScheme.addRequiredDocument(new SchemeRequiredDocument(
                DocumentTypeCode.BANK_PASSBOOK, "Bank passbook", true, 2));
        activeScheme = schemeRepository.save(activeScheme);

        draftScheme = createScheme("SCH-2026-9002", "Draft Test Scheme", SchemeStatus.DRAFT);
    }

    @Test
    @DisplayName("A scheme officer can create a draft scheme and the code is generated")
    void officerCreatesScheme() throws Exception {
        MockHttpSession session = login(officer.getUsername(), "Officer@2026");

        MvcResult result = mockMvc.perform(post("/api/schemes").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(newSchemePayload("New Support Scheme", false, 5))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.schemeCode").value(
                        org.hamcrest.Matchers.startsWith("SCH-")))
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.maxInstallments").value(1))
                .andExpect(jsonPath("$.createdByName").value("Scheme Officer"))
                .andReturn();

        long id = objectMapper.readTree(result.getResponse().getContentAsString())
                .get("id").asLong();
        assertThat(schemeRepository.findById(id)).isPresent();
        assertThat(auditEventRepository.findAll()).anyMatch(event ->
                event.getAction() == AuditAction.SCHEME_CREATED
                        && String.valueOf(id).equals(event.getEntityId()));
    }

    @Test
    @DisplayName("Beneficiaries and operational staff see active schemes only")
    void activeOnlyVisibility() throws Exception {
        MockHttpSession citizen = login(beneficiaryUser.getUsername(), "Beneficiary@2026");

        mockMvc.perform(get("/api/schemes").session(citizen))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(activeScheme.getId()));

        mockMvc.perform(get("/api/schemes").session(citizen).param("status", "DRAFT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].status").value("ACTIVE"));

        mockMvc.perform(get("/api/schemes/active").session(citizen))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        mockMvc.perform(get("/api/schemes/" + draftScheme.getId()).session(citizen))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/schemes/" + activeScheme.getId()).session(citizen))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.eligibilityRules.length()").value(2))
                .andExpect(jsonPath("$.requiredDocuments.length()").value(2))
                .andExpect(jsonPath("$.acceptingApplications").value(true));

        MockHttpSession deoSession = login(deo.getUsername(), "Deo@2026");
        mockMvc.perform(get("/api/schemes").session(deoSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));
        mockMvc.perform(get("/api/schemes/" + draftScheme.getId()).session(deoSession))
                .andExpect(status().isNotFound());

        MockHttpSession officerSession = login(officer.getUsername(), "Officer@2026");
        mockMvc.perform(get("/api/schemes").session(officerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));

        MockHttpSession reportSession = login(reports.getUsername(), "Reports@2026");
        mockMvc.perform(get("/api/schemes/" + draftScheme.getId()).session(reportSession))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("Scheme configuration requires officer or administrator; status requires administrator")
    void configurationRoleGates() throws Exception {
        MockHttpSession citizen = login(beneficiaryUser.getUsername(), "Beneficiary@2026");
        mockMvc.perform(post("/api/schemes").session(citizen).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(newSchemePayload("Citizen Scheme", false, 1))))
                .andExpect(status().isForbidden());

        MockHttpSession deoSession = login(deo.getUsername(), "Deo@2026");
        mockMvc.perform(post("/api/schemes").session(deoSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(newSchemePayload("Deo Scheme", false, 1))))
                .andExpect(status().isForbidden());

        MockHttpSession verifierSession = login(verifier.getUsername(), "Verifier@2026");
        mockMvc.perform(put("/api/schemes/" + activeScheme.getId() + "/eligibility-rules")
                        .session(verifierSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("rules", List.of()))))
                .andExpect(status().isForbidden());

        MockHttpSession officerSession = login(officer.getUsername(), "Officer@2026");
        mockMvc.perform(patch("/api/schemes/" + activeScheme.getId() + "/status")
                        .session(officerSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("status", "INACTIVE"))))
                .andExpect(status().isForbidden());

        MockHttpSession adminSession = login(admin.getUsername(), "Admin@2026");
        mockMvc.perform(patch("/api/schemes/" + activeScheme.getId() + "/status")
                        .session(adminSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("status", "INACTIVE"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("INACTIVE"));

        assertThat(auditEventRepository.findAll()).anyMatch(event ->
                event.getAction() == AuditAction.SCHEME_STATUS_CHANGED);
    }

    @Test
    @DisplayName("Duplicate scheme names and invalid installment windows are rejected")
    void validationRulesAreEnforced() throws Exception {
        MockHttpSession session = login(officer.getUsername(), "Officer@2026");

        mockMvc.perform(post("/api/schemes").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(newSchemePayload("Active Test Scheme", false, 1))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SCHEME_NAME_TAKEN"));

        mockMvc.perform(post("/api/schemes").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(newSchemePayload("Installment Scheme", true, 1))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INSTALLMENT_CONFIGURATION"));

        Map<String, Object> reversedWindow = newSchemePayload("Reversed Window Scheme", false, 1);
        reversedWindow.put("applicationOpenFrom", "2026-12-31");
        reversedWindow.put("applicationOpenTo", "2026-01-01");
        mockMvc.perform(post("/api/schemes").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(reversedWindow)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_APPLICATION_WINDOW"));

        Map<String, Object> blank = newSchemePayload("", false, 1);
        blank.put("benefitType", null);
        mockMvc.perform(post("/api/schemes").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(blank)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors").isNotEmpty());
    }

    @Test
    @DisplayName("An officer can rename and update a scheme but not to an existing name")
    void officerUpdatesScheme() throws Exception {
        MockHttpSession session = login(officer.getUsername(), "Officer@2026");
        Map<String, Object> payload = newSchemePayload("Draft Test Scheme Renamed", true, 3);
        payload.put("benefitType", "SCHOLARSHIP");
        payload.put("defaultBenefitAmount", "18000.00");

        mockMvc.perform(put("/api/schemes/" + draftScheme.getId())
                        .session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(payload)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Draft Test Scheme Renamed"))
                .andExpect(jsonPath("$.maxInstallments").value(3))
                .andExpect(jsonPath("$.allowsInstallments").value(true));

        payload.put("name", "Active Test Scheme");
        mockMvc.perform(put("/api/schemes/" + draftScheme.getId())
                        .session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(payload)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SCHEME_NAME_TAKEN"));

        assertThat(auditEventRepository.findAll()).anyMatch(event ->
                event.getAction() == AuditAction.SCHEME_UPDATED);
    }

    @Test
    @DisplayName("Eligibility rules are validated, normalized and replaced as a set")
    void eligibilityRulesAreReplaced() throws Exception {
        MockHttpSession session = login(officer.getUsername(), "Officer@2026");

        Map<String, Object> validRules = Map.of("rules", List.of(
                rule("ANNUAL_INCOME", "LTE", "250000", null, 1),
                rule("STATE", "IN", "Tamil Nadu, Kerala", null, 2),
                rule("GENDER", "EQ", "female", null, 3)));

        mockMvc.perform(put("/api/schemes/" + activeScheme.getId() + "/eligibility-rules")
                        .session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(validRules)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].fieldCode").value("ANNUAL_INCOME"))
                .andExpect(jsonPath("$[1].value1").value("TAMIL NADU,KERALA"))
                .andExpect(jsonPath("$[2].value1").value("FEMALE"));

        Map<String, Object> incompatible = Map.of("rules", List.of(
                rule("GENDER", "GT", "MALE", null, 1)));
        mockMvc.perform(put("/api/schemes/" + activeScheme.getId() + "/eligibility-rules")
                        .session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(incompatible)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_ELIGIBILITY_RULE"));

        Map<String, Object> nonNumeric = Map.of("rules", List.of(
                rule("AGE", "GTE", "adult", null, 1)));
        mockMvc.perform(put("/api/schemes/" + activeScheme.getId() + "/eligibility-rules")
                        .session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(nonNumeric)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_ELIGIBILITY_RULE"));

        mockMvc.perform(get("/api/schemes/" + activeScheme.getId() + "/eligibility-rules")
                        .session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3));

        assertThat(auditEventRepository.findAll()).anyMatch(event ->
                event.getAction() == AuditAction.SCHEME_RULES_UPDATED);
    }

    @Test
    @DisplayName("Required documents reject duplicate types and replace cleanly")
    void requiredDocumentsAreReplaced() throws Exception {
        MockHttpSession session = login(officer.getUsername(), "Officer@2026");

        Map<String, Object> duplicate = Map.of("documents", List.of(
                document("IDENTITY_PROOF", "Identity", true, 1),
                document("IDENTITY_PROOF", "Identity copy", false, 2)));
        mockMvc.perform(put("/api/schemes/" + activeScheme.getId() + "/required-documents")
                        .session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(duplicate)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("DUPLICATE_DOCUMENT_TYPE"));

        Map<String, Object> valid = Map.of("documents", List.of(
                document("INCOME_CERTIFICATE", "Income certificate", true, 2),
                document("PHOTO", "Passport photo", false, 1)));
        mockMvc.perform(put("/api/schemes/" + activeScheme.getId() + "/required-documents")
                        .session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(valid)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].documentTypeCode").value("PHOTO"))
                .andExpect(jsonPath("$[1].documentTypeCode").value("INCOME_CERTIFICATE"));

        assertThat(auditEventRepository.findAll()).anyMatch(event ->
                event.getAction() == AuditAction.SCHEME_DOCUMENTS_UPDATED);
    }

    @Test
    @DisplayName("Activating a draft scheme makes it visible to beneficiaries")
    void activationControlsBeneficiaryVisibility() throws Exception {
        MockHttpSession citizen = login(beneficiaryUser.getUsername(), "Beneficiary@2026");
        mockMvc.perform(get("/api/schemes/" + draftScheme.getId()).session(citizen))
                .andExpect(status().isNotFound());

        MockHttpSession adminSession = login(admin.getUsername(), "Admin@2026");
        mockMvc.perform(patch("/api/schemes/" + draftScheme.getId() + "/status")
                        .session(adminSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("status", "ACTIVE"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.acceptingApplications").value(true));

        mockMvc.perform(get("/api/schemes/" + draftScheme.getId()).session(citizen))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.schemeCode").value("SCH-2026-9002"));
    }

    private MockHttpSession login(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", username, "password", password))))
                .andExpect(status().isOk())
                .andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    private UserAccount createUser(String username, String password, String fullName,
                                   RoleCode role) {
        UserAccount account = new UserAccount(username, username + "@example.test",
                fixtureEncoder.encode(password), fullName);
        account.addRole(roles.get(role));
        account.setPasswordChangedAt(Instant.now());
        return userAccountRepository.save(account);
    }

    private Scheme createScheme(String code, String name, SchemeStatus status) {
        Scheme scheme = new Scheme(code, name);
        scheme.setDescription("Fictional scheme for integration tests.");
        scheme.setEligibilityCriteria("Fictional criteria text.");
        scheme.setBenefitDetails("Fictional benefit details.");
        scheme.setBenefitType(BenefitType.CASH);
        scheme.setDefaultBenefitAmount(new BigDecimal("5000.00"));
        scheme.setAllowsInstallments(false);
        scheme.setMaxInstallments(1);
        scheme.setApplicationOpenFrom(LocalDate.now().minusDays(10));
        scheme.setApplicationOpenTo(LocalDate.now().plusDays(10));
        scheme.setStatus(status);
        scheme.setCreatedBy(admin);
        return schemeRepository.save(scheme);
    }

    private Map<String, Object> newSchemePayload(String name, boolean allowsInstallments,
                                                 int maxInstallments) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("name", name);
        payload.put("description", "A fictional support scheme used for testing.");
        payload.put("eligibilityCriteria", "Applicants must meet the configured conditions.");
        payload.put("benefitDetails", "A fixed benefit paid once.");
        payload.put("benefitType", "CASH");
        payload.put("defaultBenefitAmount", "5000.00");
        payload.put("allowsInstallments", allowsInstallments);
        payload.put("maxInstallments", maxInstallments);
        payload.put("applicationOpenFrom", LocalDate.now().minusDays(5).toString());
        payload.put("applicationOpenTo", LocalDate.now().plusDays(30).toString());
        return payload;
    }

    private Map<String, Object> rule(String field, String operator, String value1,
                                     String value2, int displayOrder) {
        Map<String, Object> rule = new LinkedHashMap<>();
        rule.put("fieldCode", field);
        rule.put("operator", operator);
        rule.put("value1", value1);
        rule.put("value2", value2);
        rule.put("failureMessage", "Applicant does not meet the " + field + " condition.");
        rule.put("displayOrder", displayOrder);
        rule.put("active", true);
        return rule;
    }

    private Map<String, Object> document(String type, String label, boolean mandatory,
                                         int displayOrder) {
        Map<String, Object> document = new LinkedHashMap<>();
        document.put("documentTypeCode", type);
        document.put("label", label);
        document.put("mandatory", mandatory);
        document.put("displayOrder", displayOrder);
        return document;
    }

    private String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }
}