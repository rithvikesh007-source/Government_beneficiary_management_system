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
import com.gsbms.domain.enums.ApplicationStatus;
import com.gsbms.domain.enums.BeneficiaryCategory;
import com.gsbms.domain.enums.BenefitType;
import com.gsbms.domain.enums.Gender;
import com.gsbms.domain.enums.NotificationType;
import com.gsbms.domain.enums.RoleCode;
import com.gsbms.domain.enums.SchemeStatus;
import com.gsbms.entity.Application;
import com.gsbms.entity.Beneficiary;
import com.gsbms.entity.Role;
import com.gsbms.entity.Scheme;
import com.gsbms.entity.UserAccount;
import com.gsbms.repository.ApplicationRepository;
import com.gsbms.repository.AuditEventRepository;
import com.gsbms.repository.BeneficiaryRepository;
import com.gsbms.repository.NotificationRepository;
import com.gsbms.repository.RoleRepository;
import com.gsbms.repository.SchemeRepository;
import com.gsbms.repository.SystemSettingRepository;
import com.gsbms.repository.UserAccountRepository;
import com.gsbms.security.AppUserDetails;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * Phase 4 integration tests: beneficiary directory access, ownership and
 * assignment scoping, validation, audit coverage, status control, account
 * linking and notifications.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:gsbms_phase4;MODE=MySQL;"
                + "DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class BeneficiaryManagementTest {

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
    private SchemeRepository schemeRepository;
    @Autowired
    private ApplicationRepository applicationRepository;
    @Autowired
    private AuditEventRepository auditEventRepository;
    @Autowired
    private NotificationRepository notificationRepository;
    @Autowired
    private SystemSettingRepository systemSettingRepository;

    private Map<RoleCode, Role> roles;
    private UserAccount admin;
    private UserAccount deo;
    private UserAccount verifier;
    private UserAccount officer;
    private UserAccount disbursement;
    private UserAccount reports;
    private UserAccount beneficiaryUser;
    private UserAccount otherBeneficiaryUser;
    private Beneficiary beneficiary;
    private Beneficiary otherBeneficiary;
    private Scheme scheme;

    @BeforeEach
    void setUp() {
        auditEventRepository.deleteAll();
        notificationRepository.deleteAll();
        applicationRepository.deleteAll();
        beneficiaryRepository.deleteAll();
        schemeRepository.deleteAll();
        userAccountRepository.deleteAll();
        roleRepository.deleteAll();
        systemSettingRepository.deleteAll();

        roles = new EnumMap<>(RoleCode.class);
        for (RoleCode code : RoleCode.values()) {
            roles.put(code, roleRepository.save(new Role(code, code.name(), code.name())));
        }

        admin = createUser("ben.admin", "Admin@2026", "Beneficiary Admin",
                RoleCode.ADMINISTRATOR);
        deo = createUser("ben.deo", "Deo@2026", "Beneficiary Deo",
                RoleCode.DATA_ENTRY_OPERATOR);
        verifier = createUser("ben.verifier", "Verifier@2026", "Beneficiary Verifier",
                RoleCode.VERIFIER);
        officer = createUser("ben.officer", "Officer@2026", "Beneficiary Officer",
                RoleCode.SCHEME_OFFICER);
        disbursement = createUser("ben.disbursement", "Disburse@2026",
                "Beneficiary Disbursement", RoleCode.DISBURSEMENT_OFFICER);
        reports = createUser("ben.reports", "Reports@2026", "Beneficiary Reports",
                RoleCode.REPORT_OFFICER);
        beneficiaryUser = createUser("ben.self", "Beneficiary@2026", "Linked Citizen",
                RoleCode.BENEFICIARY);
        otherBeneficiaryUser = createUser("ben.other", "Beneficiary@2026", "Other Citizen",
                RoleCode.BENEFICIARY);

        beneficiary = createBeneficiary("BEN-2026-9001", beneficiaryUser, "Linked Citizen",
                "9000000201", "Chennai");
        otherBeneficiary = createBeneficiary("BEN-2026-9002", otherBeneficiaryUser,
                "Other Citizen", "9000000202", "Madurai");
        scheme = createScheme();
    }

    @Test
    @DisplayName("A DEO can register a beneficiary and the record is searchable")
    void deoCreatesAndSearchesBeneficiary() throws Exception {
        MockHttpSession session = login(deo.getUsername(), "Deo@2026");

        MvcResult created = mockMvc.perform(post("/api/beneficiaries").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(newBeneficiaryPayload("New Citizen", "9000000299",
                                "Salem"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.beneficiaryCode").value(
                        org.hamcrest.Matchers.startsWith("BEN-")))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.username").doesNotExist())
                .andReturn();
        long id = objectMapper.readTree(created.getResponse().getContentAsString())
                .get("id").asLong();

        mockMvc.perform(get("/api/beneficiaries").session(session)
                        .param("search", "New Citizen"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(id));

        mockMvc.perform(get("/api/beneficiaries/districts").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", org.hamcrest.Matchers.hasItem("Salem")));

        assertThat(auditEventRepository.findAll())
                .anyMatch(event -> event.getAction() == com.gsbms.domain.enums.AuditAction
                        .BENEFICIARY_CREATED
                        && String.valueOf(event.getEntityId()).equals(String.valueOf(id)));
    }

    @Test
    @DisplayName("Invalid beneficiary details are rejected with field errors")
    void validationIsEnforced() throws Exception {
        MockHttpSession session = login(deo.getUsername(), "Deo@2026");
        Map<String, Object> payload = newBeneficiaryPayload("", "12345", "");
        payload.put("annualIncome", "-5");

        mockMvc.perform(post("/api/beneficiaries").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(payload)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors").isNotEmpty());
    }

    @Test
    @DisplayName("Duplicate phone and date of birth is rejected")
    void duplicateBeneficiaryIsRejected() throws Exception {
        MockHttpSession session = login(deo.getUsername(), "Deo@2026");
        Map<String, Object> payload = newBeneficiaryPayload("Duplicate Person",
                beneficiary.getPhone(), "Chennai");
        payload.put("dateOfBirth", beneficiary.getDateOfBirth().toString());

        mockMvc.perform(post("/api/beneficiaries").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(payload)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_BENEFICIARY"));
    }

    @Test
    @DisplayName("Only directory roles can use the staff list endpoints")
    void directoryRolesAreEnforced() throws Exception {
        mockMvc.perform(get("/api/beneficiaries")
                        .session(login(beneficiaryUser.getUsername(), "Beneficiary@2026")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/beneficiaries")
                        .session(login(verifier.getUsername(), "Verifier@2026")))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/beneficiaries")
                        .session(login(reports.getUsername(), "Reports@2026")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));

        mockMvc.perform(post("/api/beneficiaries")
                        .session(login(reports.getUsername(), "Reports@2026")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(newBeneficiaryPayload("Blocked", "9000000298", "Salem"))))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("A beneficiary can read and update only their own record")
    void beneficiarySelfServiceIsOwned() throws Exception {
        MockHttpSession self = login(beneficiaryUser.getUsername(), "Beneficiary@2026");

        mockMvc.perform(get("/api/beneficiaries/me").session(self))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(beneficiary.getId()))
                .andExpect(jsonPath("$.beneficiaryCode").value("BEN-2026-9001"));

        mockMvc.perform(put("/api/beneficiaries/me").session(self).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "phone", "9000000211",
                                "email", "linked.citizen@example.test",
                                "addressLine", "44 Updated Street",
                                "district", "Chennai",
                                "state", "Tamil Nadu",
                                "pincode", "600002",
                                "occupation", "Tailor"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.phone").value("9000000211"))
                .andExpect(jsonPath("$.addressLine").value("44 Updated Street"));

        mockMvc.perform(get("/api/beneficiaries/" + otherBeneficiary.getId()).session(self))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("BENEFICIARY_RECORD_FORBIDDEN"));

        mockMvc.perform(get("/api/beneficiaries/" + beneficiary.getId())
                        .session(login(otherBeneficiaryUser.getUsername(), "Beneficiary@2026")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("A beneficiary update cannot change staff-controlled fields")
    void selfUpdateIgnoresStaffControlledFields() throws Exception {
        MockHttpSession self = login(beneficiaryUser.getUsername(), "Beneficiary@2026");
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("phone", "9000000212");
        payload.put("addressLine", "5 Contact Road");
        payload.put("district", "Chennai");
        payload.put("state", "Tamil Nadu");
        payload.put("pincode", "600003");
        payload.put("annualIncome", "1");
        payload.put("category", "GENERAL");
        payload.put("status", "INACTIVE");

        mockMvc.perform(put("/api/beneficiaries/me").session(self).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(payload)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.annualIncome").value(180000.00))
                .andExpect(jsonPath("$.category").value("OBC"))
                .andExpect(jsonPath("$.status").value("ACTIVE"));
    }

    @Test
    @DisplayName("Scoped staff can read a beneficiary only through an assigned application")
    void scopedStaffReadsRequireAssignments() throws Exception {
        MockHttpSession verifierSession = login(verifier.getUsername(), "Verifier@2026");
        MockHttpSession officerSession = login(officer.getUsername(), "Officer@2026");
        MockHttpSession disbursementSession = login(disbursement.getUsername(), "Disburse@2026");

        mockMvc.perform(get("/api/beneficiaries/" + beneficiary.getId()).session(verifierSession))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/beneficiaries/" + beneficiary.getId()).session(officerSession))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/beneficiaries/" + beneficiary.getId())
                        .session(disbursementSession))
                .andExpect(status().isForbidden());

        Application application = createApplication("APP-2026-9001", beneficiary,
                ApplicationStatus.UNDER_VERIFICATION);
        application.setAssignedVerifier(verifier);
        applicationRepository.save(application);

        mockMvc.perform(get("/api/beneficiaries/" + beneficiary.getId()).session(verifierSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(beneficiary.getId()));

        Application officerApplication = createApplication("APP-2026-9002", beneficiary,
                ApplicationStatus.UNDER_REVIEW);
        officerApplication.setAssignedOfficer(officer);
        applicationRepository.save(officerApplication);

        mockMvc.perform(get("/api/beneficiaries/" + beneficiary.getId()).session(officerSession))
                .andExpect(status().isOk());

        createApplication("APP-2026-9003", beneficiary, ApplicationStatus.APPROVED);

        mockMvc.perform(get("/api/beneficiaries/" + beneficiary.getId())
                        .session(disbursementSession))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("Only an administrator can change beneficiary status, and the linked account is notified")
    void administratorChangesStatusAndNotifiesAccount() throws Exception {
        MockHttpSession deoSession = login(deo.getUsername(), "Deo@2026");
        mockMvc.perform(patch("/api/beneficiaries/" + beneficiary.getId() + "/status")
                        .session(deoSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("status", "INACTIVE"))))
                .andExpect(status().isForbidden());

        MockHttpSession adminSession = login(admin.getUsername(), "Admin@2026");
        mockMvc.perform(patch("/api/beneficiaries/" + beneficiary.getId() + "/status")
                        .session(adminSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("status", "INACTIVE"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("INACTIVE"));

        assertThat(notificationRepository.findTop20ByUserAccountIdOrderByCreatedAtDesc(
                        beneficiaryUser.getId()))
                .anyMatch(notification -> notification.getType()
                        == NotificationType.ACCOUNT_STATUS_CHANGED);
    }

    @Test
    @DisplayName("An administrator can link an existing account once and it gains the beneficiary role")
    void administratorLinksAccount() throws Exception {
        Beneficiary unlinked = createBeneficiary("BEN-2026-9003", null, "Unlinked Citizen",
                "9000000203", "Trichy");
        UserAccount linkable = createUser("ben.linkable", "Linkable@2026", "Linkable Login",
                RoleCode.VERIFIER);

        MockHttpSession adminSession = login(admin.getUsername(), "Admin@2026");
        mockMvc.perform(post("/api/beneficiaries/" + unlinked.getId() + "/link-account")
                        .session(adminSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", linkable.getUsername()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value(linkable.getUsername()));

        UserAccount reloaded = userAccountRepository.findWithRolesById(linkable.getId())
                .orElseThrow();
        assertThat(reloaded.hasRole(RoleCode.BENEFICIARY)).isTrue();

        mockMvc.perform(post("/api/beneficiaries/" + unlinked.getId() + "/link-account")
                        .session(adminSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", beneficiaryUser.getUsername()))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BENEFICIARY_ALREADY_LINKED"));
    }

    @Test
    @DisplayName("Staff can update a beneficiary and the linked account receives a notification")
    void staffUpdateNotifiesLinkedAccount() throws Exception {
        MockHttpSession deoSession = login(deo.getUsername(), "Deo@2026");
        Map<String, Object> payload = newBeneficiaryPayload("Linked Citizen Updated",
                beneficiary.getPhone(), "Chennai");
        payload.put("dateOfBirth", beneficiary.getDateOfBirth().toString());

        mockMvc.perform(put("/api/beneficiaries/" + beneficiary.getId())
                        .session(deoSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(payload)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Linked Citizen Updated"));

        assertThat(notificationRepository.findTop20ByUserAccountIdOrderByCreatedAtDesc(
                        beneficiaryUser.getId()))
                .anyMatch(notification -> notification.getType() == NotificationType.SYSTEM);

        assertThat(auditEventRepository.findAll())
                .anyMatch(event -> event.getAction() == com.gsbms.domain.enums.AuditAction
                        .BENEFICIARY_UPDATED);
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

    private Beneficiary createBeneficiary(String code, UserAccount account, String fullName,
                                          String phone, String district) {
        Beneficiary record = new Beneficiary(code, fullName, LocalDate.of(1992, 6, 15));
        record.setGender(Gender.FEMALE);
        record.setPhone(phone);
        record.setEmail(account == null ? null : account.getEmail());
        record.setAddressLine("10 Directory Street");
        record.setDistrict(district);
        record.setState("Tamil Nadu");
        record.setPincode("600001");
        record.setAnnualIncome(new BigDecimal("180000.00"));
        record.setCategory(BeneficiaryCategory.OBC);
        record.setOccupation("Tailor");
        record.setUserAccount(account);
        record.setCreatedBy(admin);
        record.setRegisteredAt(Instant.now());
        return beneficiaryRepository.save(record);
    }

    private Scheme createScheme() {
        Scheme created = new Scheme("SCH-2026-9001", "Phase Four Test Scheme");
        created.setDescription("Fictional test scheme");
        created.setEligibilityCriteria("Fictional criteria");
        created.setBenefitDetails("Fictional benefit");
        created.setBenefitType(BenefitType.CASH);
        created.setDefaultBenefitAmount(new BigDecimal("5000.00"));
        created.setMaxInstallments(1);
        created.setStatus(SchemeStatus.ACTIVE);
        created.setCreatedBy(admin);
        return schemeRepository.save(created);
    }

    private Application createApplication(String applicationNo, Beneficiary applicant,
                                          ApplicationStatus status) {
        Application application = new Application(applicationNo, applicant, scheme);
        application.setStatus(status);
        application.setBeneficiarySnapshot("{\"fullName\":\"" + applicant.getFullName() + "\"}");
        application.setSubmittedAt(Instant.now());
        return applicationRepository.save(application);
    }

    private Map<String, Object> newBeneficiaryPayload(String fullName, String phone,
                                                      String district) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("fullName", fullName);
        payload.put("dateOfBirth", "1990-01-15");
        payload.put("gender", "MALE");
        payload.put("phone", phone);
        payload.put("email", "new.citizen@example.test");
        payload.put("addressLine", "1 New Street");
        payload.put("district", district);
        payload.put("state", "Tamil Nadu");
        payload.put("pincode", "600001");
        payload.put("annualIncome", "150000.00");
        payload.put("category", "GENERAL");
        payload.put("occupation", "Carpenter");
        return payload;
    }

    private String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }
}