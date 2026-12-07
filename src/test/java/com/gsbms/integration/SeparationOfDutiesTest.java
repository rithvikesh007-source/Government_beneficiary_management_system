package com.gsbms.integration;

import static org.hamcrest.Matchers.hasSize;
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
import com.gsbms.domain.enums.BeneficiaryStatus;
import com.gsbms.domain.enums.BenefitType;
import com.gsbms.domain.enums.EligibilityResult;
import com.gsbms.domain.enums.Gender;
import com.gsbms.domain.enums.PaymentStatus;
import com.gsbms.domain.enums.RoleCode;
import com.gsbms.domain.enums.SchemeStatus;
import com.gsbms.entity.Application;
import com.gsbms.entity.Beneficiary;
import com.gsbms.entity.Role;
import com.gsbms.entity.Scheme;
import com.gsbms.entity.UserAccount;
import com.gsbms.repository.ApplicationHistoryRepository;
import com.gsbms.repository.ApplicationRepository;
import com.gsbms.repository.AuditEventRepository;
import com.gsbms.repository.BeneficiaryRepository;
import com.gsbms.repository.BenefitRepository;
import com.gsbms.repository.DocumentRepository;
import com.gsbms.repository.NotificationRepository;
import com.gsbms.repository.RoleRepository;
import com.gsbms.repository.SchemeRepository;
import com.gsbms.repository.UserAccountRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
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
 * Separation-of-duties guarantees from the approved project plan.
 *
 * <p>Each test proves that an authenticated user with the wrong role cannot
 * perform a stage of the claim lifecycle, cannot read another citizen's
 * records, and that only the administrator reaches user and role management.
 * These are negative tests by design: the positive workflows are covered by
 * the phase-specific integration suites.</p>
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:gsbms_phase11_sod;MODE=MySQL;"
                + "DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SeparationOfDutiesTest {

    private static final String PASSWORD = "Password@2026";
    private static final LocalDate TODAY = LocalDate.now(java.time.ZoneId.of("Asia/Kolkata"));

    private final BCryptPasswordEncoder fixtureEncoder = new BCryptPasswordEncoder(4);
    private final AtomicInteger sequence = new AtomicInteger(9100);

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private UserAccountRepository userAccountRepository;
    @Autowired
    private RoleRepository roleRepository;
    @Autowired
    private BeneficiaryRepository beneficiaryRepository;
    @Autowired
    private SchemeRepository schemeRepository;
    @Autowired
    private ApplicationRepository applicationRepository;
    @Autowired
    private ApplicationHistoryRepository historyRepository;
    @Autowired
    private BenefitRepository benefitRepository;
    @Autowired
    private DocumentRepository documentRepository;
    @Autowired
    private NotificationRepository notificationRepository;
    @Autowired
    private AuditEventRepository auditEventRepository;

    private UserAccount admin;
    private UserAccount reports;
    private UserAccount deo;
    private UserAccount verifier;
    private UserAccount officer;
    private UserAccount pay;
    private UserAccount citizenOne;
    private UserAccount citizenTwo;
    private Beneficiary beneficiaryOne;
    private Beneficiary beneficiaryTwo;
    private Scheme activeScheme;
    private Application submittedClaim;
    private Application underVerificationClaim;
    private Application underReviewClaim;
    private Application payableClaim;
    private Application otherCitizenClaim;

    @BeforeEach
    void setUp() {
        auditEventRepository.deleteAll();
        notificationRepository.deleteAll();
        documentRepository.deleteAll();
        benefitRepository.deleteAll();
        historyRepository.deleteAll();
        applicationRepository.deleteAll();
        beneficiaryRepository.deleteAll();
        schemeRepository.deleteAll();
        userAccountRepository.deleteAll();
        roleRepository.deleteAll();

        Map<RoleCode, Role> roles = new EnumMap<>(RoleCode.class);
        for (RoleCode code : RoleCode.values()) {
            roles.put(code, roleRepository.save(new Role(code, code.name(), code.name())));
        }

        admin = createUser(roles, "phase11.admin", RoleCode.ADMINISTRATOR);
        reports = createUser(roles, "phase11.reports", RoleCode.REPORT_OFFICER);
        deo = createUser(roles, "phase11.deo", RoleCode.DATA_ENTRY_OPERATOR);
        verifier = createUser(roles, "phase11.verifier", RoleCode.VERIFIER);
        officer = createUser(roles, "phase11.officer", RoleCode.SCHEME_OFFICER);
        pay = createUser(roles, "phase11.pay", RoleCode.DISBURSEMENT_OFFICER);
        citizenOne = createUser(roles, "phase11.citizen1", RoleCode.BENEFICIARY);
        citizenTwo = createUser(roles, "phase11.citizen2", RoleCode.BENEFICIARY);

        beneficiaryOne = createBeneficiary("BEN-2026-9101", "Kavya Phase Eleven", citizenOne);
        beneficiaryTwo = createBeneficiary("BEN-2026-9102", "Arun Phase Eleven", citizenTwo);

        activeScheme = createScheme("SCH-2026-9101");

        submittedClaim = createApplication(ApplicationStatus.SUBMITTED, beneficiaryOne,
                null, null, EligibilityResult.ELIGIBLE);
        underVerificationClaim = createApplication(ApplicationStatus.UNDER_VERIFICATION,
                beneficiaryOne, verifier, null, EligibilityResult.ELIGIBLE);
        underReviewClaim = createApplication(ApplicationStatus.UNDER_REVIEW, beneficiaryOne,
                verifier, officer, EligibilityResult.ELIGIBLE);
        payableClaim = createApplication(ApplicationStatus.PENDING_DISBURSEMENT, beneficiaryOne,
                verifier, officer, EligibilityResult.ELIGIBLE);
        otherCitizenClaim = createApplication(ApplicationStatus.SUBMITTED, beneficiaryTwo,
                null, null, EligibilityResult.NOT_EVALUATED);
    }

    /* ------------------------------------------------------------------ */
    /* Verifier is the only role that reviews documents or completes       */
    /* verification.                                                       */
    /* ------------------------------------------------------------------ */

    @Test
    @DisplayName("A scheme officer cannot verify documents or complete verification")
    void schemeOfficerCannotVerify() throws Exception {
        MockHttpSession session = login(officer.getUsername());

        expectForbidden(post("/api/applications/{id}/claim-verification",
                underVerificationClaim.getId()).session(session).with(csrf()));
        expectForbidden(post("/api/applications/{id}/verification",
                underVerificationClaim.getId()).session(session).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(verificationBody()));
        expectForbidden(post("/api/applications/{id}/documents/{documentId}/review",
                underVerificationClaim.getId(), 999_999L).session(session).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"decision\":\"VERIFY\"}"));
    }

    @Test
    @DisplayName("Administrators and other staff cannot complete verification")
    void onlyVerifierCompletesVerification() throws Exception {
        for (UserAccount staff : new UserAccount[]{admin, reports, deo, pay, officer}) {
            expectForbidden(post("/api/applications/{id}/verification",
                    underVerificationClaim.getId())
                    .session(login(staff.getUsername())).with(csrf())
                    .contentType(MediaType.APPLICATION_JSON).content(verificationBody()));
        }
    }

    /* ------------------------------------------------------------------ */
    /* Scheme officer is the only role that decides.                        */
    /* ------------------------------------------------------------------ */

    @Test
    @DisplayName("A verifier cannot approve, reject or claim review")
    void verifierCannotDecide() throws Exception {
        MockHttpSession session = login(verifier.getUsername());

        expectForbidden(post("/api/applications/{id}/decision", underReviewClaim.getId())
                .session(session).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(decisionBody()));
        expectForbidden(post("/api/applications/{id}/claim-review", underReviewClaim.getId())
                .session(session).with(csrf()));
        expectForbidden(post("/api/applications/{id}/cancel", underReviewClaim.getId())
                .session(session).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"Fictional cancellation attempt by a verifier.\"}"));
    }

    @Test
    @DisplayName("A disbursement officer cannot approve or edit a decision")
    void disbursementOfficerCannotApprove() throws Exception {
        MockHttpSession session = login(pay.getUsername());

        expectForbidden(post("/api/applications/{id}/decision", underReviewClaim.getId())
                .session(session).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(decisionBody()));
        expectForbidden(post("/api/applications/{id}/verification",
                underVerificationClaim.getId()).session(session).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(verificationBody()));
        expectForbidden(post("/api/applications/{id}/claim-verification",
                underVerificationClaim.getId()).session(session).with(csrf()));
        expectForbidden(post("/api/applications/{id}/claim-review", underReviewClaim.getId())
                .session(session).with(csrf()));
    }

    @Test
    @DisplayName("Only the scheme officer passes the review-claim guard")
    void onlySchemeOfficerClaimsReview() throws Exception {
        for (UserAccount staff : new UserAccount[]{admin, reports, deo, verifier, pay}) {
            expectForbidden(post("/api/applications/{id}/claim-review", underReviewClaim.getId())
                    .session(login(staff.getUsername())).with(csrf()));
        }
    }

    /* ------------------------------------------------------------------ */
    /* Data entry cannot perform any later stage.                          */
    /* ------------------------------------------------------------------ */

    @Test
    @DisplayName("A data entry operator cannot verify, approve or disburse")
    void dataEntryOperatorCannotAdvanceTheClaim() throws Exception {
        MockHttpSession session = login(deo.getUsername());

        expectForbidden(post("/api/applications/{id}/claim-verification",
                submittedClaim.getId()).session(session).with(csrf()));
        expectForbidden(post("/api/applications/{id}/verification",
                underVerificationClaim.getId()).session(session).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(verificationBody()));
        expectForbidden(post("/api/applications/{id}/decision", underReviewClaim.getId())
                .session(session).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(decisionBody()));
        expectForbidden(post("/api/applications/{id}/benefits", payableClaim.getId())
                .session(session).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(disbursementBody()));
    }

    @Test
    @DisplayName("Only the assigned stage roles reach the assignment endpoints")
    void assignmentIsAdministratorOnly() throws Exception {
        for (UserAccount staff : new UserAccount[]{reports, deo, verifier, officer, pay}) {
            MockHttpSession session = login(staff.getUsername());
            expectForbidden(post("/api/applications/{id}/assign-verifier",
                    submittedClaim.getId()).session(session).with(csrf())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"userId\":" + verifier.getId() + "}"));
            expectForbidden(post("/api/applications/{id}/assign-officer",
                    underReviewClaim.getId()).session(session).with(csrf())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"userId\":" + officer.getId() + "}"));
        }
    }

    /* ------------------------------------------------------------------ */
    /* Citizen IDOR                                                        */
    /* ------------------------------------------------------------------ */

    @Test
    @DisplayName("A beneficiary cannot read another citizen's beneficiary record")
    void beneficiaryCannotReadAnotherProfile() throws Exception {
        expectForbidden(get("/api/beneficiaries/{id}", beneficiaryTwo.getId())
                        .session(login(citizenOne.getUsername())),
                "BENEFICIARY_RECORD_FORBIDDEN");

        mockMvc.perform(get("/api/beneficiaries/me")
                        .session(login(citizenOne.getUsername())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.beneficiaryCode").value("BEN-2026-9101"));
    }

    @Test
    @DisplayName("A beneficiary cannot read another citizen's application, timeline or documents")
    void beneficiaryCannotReadAnotherApplication() throws Exception {
        MockHttpSession session = login(citizenOne.getUsername());
        long otherId = otherCitizenClaim.getId();

        expectForbidden(get("/api/applications/{id}", otherId).session(session),
                "APPLICATION_FORBIDDEN");
        expectForbidden(get("/api/applications/{id}/history", otherId).session(session),
                "APPLICATION_FORBIDDEN");
        expectForbidden(get("/api/applications/{id}/documents", otherId).session(session),
                "APPLICATION_FORBIDDEN");

        mockMvc.perform(get("/api/applications/{id}", submittedClaim.getId()).session(session))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("A beneficiary cannot use staff-only directories or write endpoints")
    void beneficiaryCannotUseStaffEndpoints() throws Exception {
        MockHttpSession session = login(citizenOne.getUsername());

        expectForbidden(get("/api/beneficiaries").session(session));
        expectForbidden(get("/api/beneficiaries/districts").session(session));
        expectForbidden(post("/api/beneficiaries").session(session).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(beneficiaryBody("9876543210")));
        expectForbidden(get("/api/reports/applications").session(session));
        expectForbidden(get("/api/reports/beneficiaries").session(session));
        expectForbidden(get("/api/users").session(session));
        expectForbidden(get("/api/roles").session(session));
    }

    /* ------------------------------------------------------------------ */
    /* Report Officer read-only                                            */
    /* ------------------------------------------------------------------ */

    @Test
    @DisplayName("A report officer has no write access anywhere")
    void reportOfficerHasNoWriteAccess() throws Exception {
        MockHttpSession session = login(reports.getUsername());

        expectForbidden(post("/api/beneficiaries").session(session).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(beneficiaryBody("9876543211")));
        expectForbidden(patch("/api/beneficiaries/{id}/status", beneficiaryOne.getId())
                .session(session).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"INACTIVE\"}"));
        expectForbidden(put("/api/schemes/{id}/eligibility-rules", activeScheme.getId())
                .session(session).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"rules\":[]}"));
        expectForbidden(post("/api/applications").session(session).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"beneficiaryId\":" + beneficiaryOne.getId()
                        + ",\"schemeId\":" + activeScheme.getId() + "}"));
        expectForbidden(post("/api/applications/{id}/claim-verification",
                submittedClaim.getId()).session(session).with(csrf()));
        expectForbidden(post("/api/applications/{id}/decision", underReviewClaim.getId())
                .session(session).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(decisionBody()));
        expectForbidden(post("/api/applications/{id}/benefits", payableClaim.getId())
                .session(session).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(disbursementBody()));
        expectForbidden(post("/api/users").session(session).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(userBody("phase11.extra")));
        expectForbidden(post("/api/users/{id}/reset-password", officer.getId())
                .session(session).with(csrf()));
        expectForbidden(put("/api/users/{id}/roles", officer.getId())
                .session(session).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"roles\":[\"VERIFIER\"]}"));
        expectForbidden(patch("/api/users/{id}/status", officer.getId())
                .session(session).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"INACTIVE\"}"));
    }

    @Test
    @DisplayName("A report officer still has read-only access to report registers")
    void reportOfficerKeepsReadAccess() throws Exception {
        MockHttpSession session = login(reports.getUsername());

        mockMvc.perform(get("/api/reports/dashboard").session(session))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/reports/applications").session(session))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/reports/beneficiaries").session(session))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/beneficiaries").session(session))
                .andExpect(status().isOk());
    }

    /* ------------------------------------------------------------------ */
    /* Administrator-only administration                                   */
    /* ------------------------------------------------------------------ */

    @Test
    @DisplayName("Only the administrator manages users and roles")
    void onlyAdministratorManagesUsersAndRoles() throws Exception {
        String[] nonAdmins = {"phase11.reports", "phase11.deo", "phase11.verifier",
                "phase11.officer", "phase11.pay", "phase11.citizen1"};

        for (String username : nonAdmins) {
            MockHttpSession session = login(username);

            expectForbidden(get("/api/users").session(session));
            expectForbidden(get("/api/roles").session(session));
            expectForbidden(post("/api/users").session(session).with(csrf())
                    .contentType(MediaType.APPLICATION_JSON).content(userBody("phase11.blocked")));
            expectForbidden(post("/api/users/{id}/reset-password", officer.getId())
                    .session(session).with(csrf()));
            expectForbidden(put("/api/users/{id}/roles", officer.getId())
                    .session(session).with(csrf())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"roles\":[\"ADMINISTRATOR\"]}"));
            expectForbidden(patch("/api/users/{id}/status", officer.getId())
                    .session(session).with(csrf())
                    .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"LOCKED\"}"));
        }
    }

    @Test
    @DisplayName("The administrator reaches user and role management")
    void administratorManagesUsersAndRoles() throws Exception {
        MockHttpSession session = login(admin.getUsername());

        mockMvc.perform(get("/api/users").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(8)));
        mockMvc.perform(get("/api/roles").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(RoleCode.values().length)));
    }

    /* ------------------------------------------------------------------ */
    /* Helpers                                                             */
    /* ------------------------------------------------------------------ */

    private void expectForbidden(
            org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request)
            throws Exception {
        expectForbidden(request, "ACCESS_DENIED");
    }

    private void expectForbidden(
            org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request,
            String expectedCode) throws Exception {
        var actions = mockMvc.perform(request).andExpect(status().isForbidden());
        if (expectedCode == null) {
            actions.andExpect(jsonPath("$.code").isNotEmpty());
        } else {
            actions.andExpect(jsonPath("$.code").value(expectedCode));
        }
    }

    private String verificationBody() {
        return "{\"outcome\":\"COMPLETE\","
                + "\"remarks\":\"Fictional verification decision for the test.\"}";
    }

    private String decisionBody() {
        return "{\"decision\":\"APPROVE\","
                + "\"remarks\":\"Fictional approval decision for the test.\"}";
    }

    private String disbursementBody() {
        return "{\"benefitType\":\"CASH\",\"amount\":1000.00,"
                + "\"disbursementDate\":\"" + TODAY + "\",\"paymentStatus\":\"COMPLETED\","
                + "\"paymentReference\":\"SOD-TEST\",\"remarks\":\"Fictional test payment.\"}";
    }

    private String beneficiaryBody(String phone) {
        return "{\"fullName\":\"Fictional Test Citizen\",\"dateOfBirth\":\"1992-04-18\","
                + "\"gender\":\"FEMALE\",\"phone\":\"" + phone + "\","
                + "\"email\":\"fictional.phase11@example.test\","
                + "\"addressLine\":\"24 Fictional Street\",\"district\":\"Madurai\","
                + "\"state\":\"Tamil Nadu\",\"pincode\":\"625001\","
                + "\"annualIncome\":180000.00,\"category\":\"OBC\",\"occupation\":\"Weaver\"}";
    }

    private String userBody(String username) {
        return "{\"username\":\"" + username + "\",\"email\":\"" + username
                + "@example.test\",\"fullName\":\"Fictional Staff\","
                + "\"phone\":\"9876543212\",\"roles\":[\"VERIFIER\"]}";
    }

    private UserAccount createUser(Map<RoleCode, Role> roles, String username, RoleCode role) {
        UserAccount account = new UserAccount(username, username + "@example.test",
                fixtureEncoder.encode(PASSWORD), username);
        account.addRole(roles.get(role));
        account.setPasswordChangedAt(Instant.now());
        return userAccountRepository.save(account);
    }

    private Beneficiary createBeneficiary(String code, String fullName, UserAccount account) {
        Beneficiary beneficiary = new Beneficiary(code, fullName, LocalDate.of(1992, 4, 18));
        beneficiary.setUserAccount(account);
        beneficiary.setGender(Gender.FEMALE);
        beneficiary.setPhone("98765" + code.substring(code.length() - 5));
        beneficiary.setEmail(code.toLowerCase() + "@example.test");
        beneficiary.setAddressLine("24 Fictional Street");
        beneficiary.setDistrict("Madurai");
        beneficiary.setState("Tamil Nadu");
        beneficiary.setPincode("625001");
        beneficiary.setAnnualIncome(new BigDecimal("180000.00"));
        beneficiary.setCategory(BeneficiaryCategory.OBC);
        beneficiary.setOccupation("Weaver");
        beneficiary.setStatus(BeneficiaryStatus.ACTIVE);
        beneficiary.setCreatedBy(admin);
        return beneficiaryRepository.save(beneficiary);
    }

    private Scheme createScheme(String code) {
        Scheme scheme = new Scheme(code, "Phase Eleven Separation Scheme");
        scheme.setDescription("Fictional scheme used by separation-of-duties tests.");
        scheme.setEligibilityCriteria("No eligibility rules are configured for this test scheme.");
        scheme.setBenefitDetails("A fixed fictional benefit.");
        scheme.setBenefitType(BenefitType.CASH);
        scheme.setDefaultBenefitAmount(new BigDecimal("5000.00"));
        scheme.setAllowsInstallments(true);
        scheme.setMaxInstallments(4);
        scheme.setApplicationOpenFrom(TODAY.minusDays(30));
        scheme.setApplicationOpenTo(TODAY.plusDays(30));
        scheme.setStatus(SchemeStatus.ACTIVE);
        scheme.setCreatedBy(admin);
        return schemeRepository.save(scheme);
    }

    private Application createApplication(ApplicationStatus applicationStatus,
                                          Beneficiary beneficiary, UserAccount assignedVerifier,
                                          UserAccount assignedOfficer,
                                          EligibilityResult eligibility) {
        Application application = new Application("APP-2026-P11-"
                + sequence.incrementAndGet(), beneficiary, activeScheme);
        application.setStatus(applicationStatus);
        application.setEligibilityResult(eligibility);
        application.setBeneficiarySnapshot("{\"fullName\":\"" + beneficiary.getFullName() + "\"}");
        application.setAssignedVerifier(assignedVerifier);
        application.setAssignedOfficer(assignedOfficer);
        return applicationRepository.save(application);
    }

    private MockHttpSession login(String username) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("username", username, "password", PASSWORD))))
                .andExpect(status().isOk())
                .andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }
}
