package com.gsbms.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gsbms.domain.enums.ApplicationStatus;
import com.gsbms.domain.enums.BeneficiaryCategory;
import com.gsbms.domain.enums.BeneficiaryStatus;
import com.gsbms.domain.enums.BenefitType;
import com.gsbms.domain.enums.EligibilityResult;
import com.gsbms.domain.enums.Gender;
import com.gsbms.domain.enums.NotificationType;
import com.gsbms.domain.enums.PaymentStatus;
import com.gsbms.domain.enums.RoleCode;
import com.gsbms.domain.enums.SchemeStatus;
import com.gsbms.entity.Application;
import com.gsbms.entity.Beneficiary;
import com.gsbms.entity.Benefit;
import com.gsbms.entity.Notification;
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
import java.time.ZoneId;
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
 * Phase 10 integration tests: self-scoped in-app notifications, the
 * role-shaped dashboard, scoped report registers, CSV export security and
 * role-based access to every new endpoint.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:gsbms_phase10;MODE=MySQL;"
                + "DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class NotificationAndReportTest {

    private static final String PASSWORD = "Password@2026";
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Kolkata");
    private static final LocalDate TODAY = LocalDate.now(BUSINESS_ZONE);

    private final BCryptPasswordEncoder fixtureEncoder = new BCryptPasswordEncoder(4);
    private final AtomicInteger schemeSequence = new AtomicInteger(7100);
    private final AtomicInteger applicationSequence = new AtomicInteger(8000);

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
    private Scheme draftScheme;
    private Application submittedClaim;
    private Application approvedClaim;
    private Application verifiedClaim;
    private Application rejectedClaim;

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

        admin = createUser(roles, "phase10.admin", "Phase Ten Admin", RoleCode.ADMINISTRATOR);
        reports = createUser(roles, "phase10.reports", "Phase Ten Reports", RoleCode.REPORT_OFFICER);
        deo = createUser(roles, "phase10.deo", "Phase Ten Data Entry",
                RoleCode.DATA_ENTRY_OPERATOR);
        verifier = createUser(roles, "phase10.verifier", "Phase Ten Verifier", RoleCode.VERIFIER);
        officer = createUser(roles, "phase10.officer", "Phase Ten Officer", RoleCode.SCHEME_OFFICER);
        pay = createUser(roles, "phase10.pay", "Phase Ten Disbursement",
                RoleCode.DISBURSEMENT_OFFICER);
        citizenOne = createUser(roles, "phase10.citizen1", "Citizen One", RoleCode.BENEFICIARY);
        citizenTwo = createUser(roles, "phase10.citizen2", "Citizen Two", RoleCode.BENEFICIARY);

        beneficiaryOne = createBeneficiary("BEN-2026-7101", "Kavya Phase Ten", "Madurai",
                BeneficiaryCategory.OBC, citizenOne);
        beneficiaryTwo = createBeneficiary("BEN-2026-7102", "Arun Phase Ten", "Chennai",
                BeneficiaryCategory.SC, citizenTwo);

        activeScheme = createScheme("SCH-2026-7101", "Phase Ten Active Scheme",
                SchemeStatus.ACTIVE);
        draftScheme = createScheme("SCH-2026-7102", "Phase Ten Draft Scheme",
                SchemeStatus.DRAFT);

        submittedClaim = createApplication(beneficiaryOne, activeScheme,
                ApplicationStatus.SUBMITTED, null, null, TODAY.minusDays(1),
                EligibilityResult.ELIGIBLE);
        approvedClaim = createApplication(beneficiaryOne, activeScheme,
                ApplicationStatus.APPROVED, null, officer, TODAY.minusDays(2),
                EligibilityResult.ELIGIBLE);
        verifiedClaim = createApplication(beneficiaryTwo, draftScheme,
                ApplicationStatus.VERIFIED, verifier, null, TODAY.minusDays(3),
                EligibilityResult.NOT_EVALUATED);
        rejectedClaim = createApplication(beneficiaryTwo, draftScheme,
                ApplicationStatus.REJECTED, null, null, TODAY.minusDays(10),
                EligibilityResult.INELIGIBLE);

        saveBenefit(approvedClaim, 1, new BigDecimal("2500.00"), TODAY.minusDays(2),
                PaymentStatus.COMPLETED);
        saveBenefit(verifiedClaim, 1, new BigDecimal("1000.00"), TODAY.minusDays(1),
                PaymentStatus.PENDING);
    }

    /* ------------------------------------------------------------------ */
    /* Notifications                                                       */
    /* ------------------------------------------------------------------ */

    @Test
    @DisplayName("Notifications are read and updated only by their owner")
    void notificationsAreScopedToTheirOwner() throws Exception {
        Notification first = notificationRepository.save(new Notification(citizenOne,
                NotificationType.APPLICATION_SUBMITTED, "Application received",
                "Your application was submitted.", "APPLICATION", submittedClaim.getId()));
        Notification second = notificationRepository.save(new Notification(citizenOne,
                NotificationType.SYSTEM, "Profile reminder",
                "Keep your contact details current.", null, null));
        Notification other = notificationRepository.save(new Notification(citizenTwo,
                NotificationType.APPLICATION_APPROVED, "Someone else's message",
                "This belongs to the other citizen.", "APPLICATION", approvedClaim.getId()));

        MockHttpSession one = login(citizenOne.getUsername());
        mockMvc.perform(get("/api/notifications").session(one))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[*].title",
                        containsInAnyOrder("Application received", "Profile reminder")));

        mockMvc.perform(get("/api/notifications").param("unreadOnly", "true").session(one))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));

        mockMvc.perform(get("/api/notifications/unread-count").session(one))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(2))
                .andExpect(jsonPath("$.pollSeconds").value(30));

        // A citizen cannot mark another citizen's notification as read.
        mockMvc.perform(patch("/api/notifications/{id}/read", other.getId())
                        .session(login(citizenTwo.getUsername())).with(csrf()))
                .andExpect(status().isNoContent());
        other = notificationRepository.findById(other.getId()).orElseThrow();
        assertThat(other.isRead()).isTrue();

        mockMvc.perform(patch("/api/notifications/{id}/read", other.getId())
                        .session(one).with(csrf()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOTIFICATION_NOT_FOUND"));

        mockMvc.perform(patch("/api/notifications/{id}/read", first.getId())
                        .session(one).with(csrf()))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/notifications/unread-count").session(one))
                .andExpect(jsonPath("$.count").value(1));

        mockMvc.perform(patch("/api/notifications/read-all").session(one).with(csrf()))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/notifications/unread-count").session(one))
                .andExpect(jsonPath("$.count").value(0));

        second = notificationRepository.findById(second.getId()).orElseThrow();
        assertThat(second.isRead()).isTrue();
        assertThat(second.getReadAt()).isNotNull();

        // The other citizen still sees exactly their own single message.
        mockMvc.perform(get("/api/notifications").session(login(citizenTwo.getUsername())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].title").value("Someone else's message"));
    }

    /* ------------------------------------------------------------------ */
    /* Role-shaped dashboard                                               */
    /* ------------------------------------------------------------------ */

    @Test
    @DisplayName("A beneficiary dashboard contains only self-scoped figures")
    void beneficiaryDashboardIsSelfScoped() throws Exception {
        notificationRepository.save(new Notification(citizenOne, NotificationType.SYSTEM,
                "Unread notice", "One unread message.", null, null));

        mockMvc.perform(get("/api/reports/dashboard").session(login(citizenOne.getUsername())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.scope").value("BENEFICIARY"))
                .andExpect(jsonPath("$.primaryRole").value("BENEFICIARY"))
                .andExpect(jsonPath("$.system").doesNotExist())
                .andExpect(jsonPath("$.queues", hasSize(0)))
                .andExpect(jsonPath("$.personal.totalApplications").value(2))
                .andExpect(jsonPath("$.personal.pendingApplications").value(1))
                .andExpect(jsonPath("$.personal.approvedApplications").value(1))
                .andExpect(jsonPath("$.personal.rejectedApplications").value(0))
                .andExpect(jsonPath("$.personal.draftApplications").value(0))
                .andExpect(jsonPath("$.personal.receivedAmount").value(2500.00))
                .andExpect(jsonPath("$.personal.unreadNotifications").value(1));

        // The second citizen has no completed payment and one rejected claim.
        mockMvc.perform(get("/api/reports/dashboard").session(login(citizenTwo.getUsername())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.personal.totalApplications").value(2))
                .andExpect(jsonPath("$.personal.pendingApplications").value(1))
                .andExpect(jsonPath("$.personal.approvedApplications").value(0))
                .andExpect(jsonPath("$.personal.rejectedApplications").value(1))
                .andExpect(jsonPath("$.personal.receivedAmount").exists());
    }

    @Test
    @DisplayName("Staff dashboards expose only the aggregates and queues for their role")
    void staffDashboardIsRoleShaped() throws Exception {
        mockMvc.perform(get("/api/reports/dashboard").session(login(admin.getUsername())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.scope").value("STAFF"))
                .andExpect(jsonPath("$.personal").doesNotExist())
                .andExpect(jsonPath("$.system.totalBeneficiaries").value(2))
                .andExpect(jsonPath("$.system.activeSchemes").value(1))
                .andExpect(jsonPath("$.system.totalApplications").value(4))
                .andExpect(jsonPath("$.system.pendingApplications").value(2))
                .andExpect(jsonPath("$.system.approvedApplications").value(1))
                .andExpect(jsonPath("$.system.rejectedApplications").value(1))
                .andExpect(jsonPath("$.system.totalDisbursedAmount").value(2500.00))
                .andExpect(jsonPath("$.queues[?(@.code == 'PENDING_APPLICATIONS')].count")
                        .value(org.hamcrest.Matchers.hasItem(2)))
                .andExpect(jsonPath("$.queues[?(@.code == 'PENDING_DISBURSEMENT')].count")
                        .value(org.hamcrest.Matchers.hasItem(1)));

        mockMvc.perform(get("/api/reports/dashboard").session(login(reports.getUsername())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.system.totalApplications").value(4));

        // Operational staff never receive organisation-wide totals.
        mockMvc.perform(get("/api/reports/dashboard").session(login(verifier.getUsername())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.scope").value("STAFF"))
                .andExpect(jsonPath("$.system").doesNotExist())
                .andExpect(jsonPath("$.personal").doesNotExist())
                .andExpect(jsonPath("$.queues[?(@.code == 'UNCLAIMED_VERIFICATION')].count")
                        .value(org.hamcrest.Matchers.hasItem(1)))
                .andExpect(jsonPath("$.queues[?(@.code == 'MY_VERIFICATION')].count")
                        .value(org.hamcrest.Matchers.hasItem(1)));

        mockMvc.perform(get("/api/reports/dashboard").session(login(officer.getUsername())))
                .andExpect(jsonPath("$.system").doesNotExist())
                .andExpect(jsonPath("$.queues[?(@.code == 'UNCLAIMED_REVIEW')].count")
                        .value(org.hamcrest.Matchers.hasItem(1)));

        mockMvc.perform(get("/api/reports/dashboard").session(login(pay.getUsername())))
                .andExpect(jsonPath("$.system").doesNotExist())
                .andExpect(jsonPath("$.queues[?(@.code == 'AWAITING_DISBURSEMENT')].count")
                        .value(org.hamcrest.Matchers.hasItem(1)));

        mockMvc.perform(get("/api/reports/dashboard").session(login(deo.getUsername())))
                .andExpect(jsonPath("$.system").doesNotExist())
                .andExpect(jsonPath("$.queues[?(@.code == 'DRAFTS')]").exists())
                .andExpect(jsonPath("$.queues[?(@.code == 'BENEFICIARIES')].count")
                        .value(org.hamcrest.Matchers.hasItem(2)));
    }

    /* ------------------------------------------------------------------ */
    /* Registers                                                           */
    /* ------------------------------------------------------------------ */

    @Test
    @DisplayName("The application register applies date, scheme and status filters")
    void applicationRegisterAppliesFilters() throws Exception {
        MockHttpSession session = login(admin.getUsername());

        mockMvc.perform(get("/api/reports/applications").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(4));

        mockMvc.perform(get("/api/reports/applications")
                        .param("status", "APPROVED").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].applicationNo")
                        .value(approvedClaim.getApplicationNo()))
                .andExpect(jsonPath("$.content[0].beneficiaryCode").value("BEN-2026-7101"))
                .andExpect(jsonPath("$.content[0].schemeCode").value("SCH-2026-7101"));

        mockMvc.perform(get("/api/reports/applications")
                        .param("schemeId", String.valueOf(activeScheme.getId())).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));

        mockMvc.perform(get("/api/reports/applications")
                        .param("from", TODAY.minusDays(2).toString())
                        .param("to", TODAY.minusDays(1).toString())
                        .session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));

        mockMvc.perform(get("/api/reports/applications")
                        .param("to", TODAY.minusDays(3).toString()).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));

        mockMvc.perform(get("/api/reports/applications")
                        .param("search", "Arun").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));

        mockMvc.perform(get("/api/reports/applications")
                        .param("eligibility", "INELIGIBLE").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(rejectedClaim.getId()));
    }

    @Test
    @DisplayName("Operational staff see only their own application scope")
    void applicationRegisterIsScopedByRole() throws Exception {
        mockMvc.perform(get("/api/reports/applications").session(login(deo.getUsername())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(4));

        mockMvc.perform(get("/api/reports/applications").session(login(verifier.getUsername())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[*].applicationNo", containsInAnyOrder(
                        submittedClaim.getApplicationNo(), verifiedClaim.getApplicationNo())));

        mockMvc.perform(get("/api/reports/applications").session(login(officer.getUsername())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[*].applicationNo", containsInAnyOrder(
                        approvedClaim.getApplicationNo(), verifiedClaim.getApplicationNo())));

        mockMvc.perform(get("/api/reports/applications").session(login(pay.getUsername())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].applicationNo")
                        .value(approvedClaim.getApplicationNo()));
    }

    @Test
    @DisplayName("Beneficiary and scheme registers are reserved for report roles")
    void globalRegistersRequireGlobalReportRoles() throws Exception {
        mockMvc.perform(get("/api/reports/beneficiaries").session(login(admin.getUsername())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[*].beneficiaryCode", containsInAnyOrder(
                        "BEN-2026-7101", "BEN-2026-7102")));

        mockMvc.perform(get("/api/reports/beneficiaries")
                        .param("district", "Madurai").session(login(reports.getUsername())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].fullName").value("Kavya Phase Ten"));

        mockMvc.perform(get("/api/reports/beneficiaries")
                        .param("category", "SC").session(login(admin.getUsername())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));

        for (UserAccount staff : new UserAccount[]{verifier, officer, deo, pay, citizenOne}) {
            mockMvc.perform(get("/api/reports/beneficiaries")
                            .session(login(staff.getUsername())))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get("/api/reports/schemes").session(login(staff.getUsername())))
                    .andExpect(status().isForbidden());
        }

        mockMvc.perform(get("/api/reports/schemes").session(login(admin.getUsername())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].schemeCode").value("SCH-2026-7101"))
                .andExpect(jsonPath("$[0].totalApplications").value(2))
                .andExpect(jsonPath("$[0].approvedApplications").value(1))
                .andExpect(jsonPath("$[0].disbursedAmount").value(2500.00));

        mockMvc.perform(get("/api/reports/schemes")
                        .param("status", "DRAFT").session(login(reports.getUsername())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].schemeCode").value("SCH-2026-7102"));
    }

    @Test
    @DisplayName("The disbursement register and summary are limited to payment roles")
    void disbursementReportsAreLimitedToPaymentRoles() throws Exception {
        mockMvc.perform(get("/api/reports/disbursements").session(login(pay.getUsername())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));

        mockMvc.perform(get("/api/reports/disbursements")
                        .param("status", "COMPLETED").session(login(admin.getUsername())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].amount").value(2500.00))
                .andExpect(jsonPath("$.content[0].paymentStatus").value("COMPLETED"));

        mockMvc.perform(get("/api/reports/disbursements")
                        .param("schemeId", String.valueOf(activeScheme.getId()))
                        .session(login(reports.getUsername())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));

        mockMvc.perform(get("/api/reports/disbursements/summary")
                        .session(login(pay.getUsername())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.paymentStatus == 'COMPLETED')].count")
                        .value(org.hamcrest.Matchers.hasItem(1)))
                .andExpect(jsonPath("$[?(@.paymentStatus == 'COMPLETED')].totalAmount")
                        .isNotEmpty());

        for (UserAccount staff : new UserAccount[]{verifier, officer, deo, citizenOne}) {
            mockMvc.perform(get("/api/reports/disbursements")
                            .session(login(staff.getUsername())))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get("/api/reports/disbursements/summary")
                            .session(login(staff.getUsername())))
                    .andExpect(status().isForbidden());
        }

        // Beneficiaries never receive report access, not even for their own rows.
        mockMvc.perform(get("/api/reports/applications")
                        .session(login(citizenOne.getUsername())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }

    @Test
    @DisplayName("An inverted date range is rejected with a clear error")
    void invertedDateRangeIsRejected() throws Exception {
        MockHttpSession session = login(admin.getUsername());
        String from = TODAY.toString();
        String to = TODAY.minusDays(5).toString();

        for (String endpoint : new String[]{"/api/reports/applications",
                "/api/reports/beneficiaries", "/api/reports/schemes",
                "/api/reports/disbursements"}) {
            mockMvc.perform(get(endpoint).param("from", from).param("to", to).session(session))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_REPORT_RANGE"));
        }
    }

    /* ------------------------------------------------------------------ */
    /* CSV export                                                          */
    /* ------------------------------------------------------------------ */

    @Test
    @DisplayName("CSV exports use a BOM, quote special values and neutralise formulas")
    void csvExportEscapesUntrustedText() throws Exception {
        beneficiaryOne.setFullName("=SUM(1,2), \"Kavya\"");
        beneficiaryRepository.save(beneficiaryOne);

        MvcResult result = mockMvc.perform(get("/api/reports/beneficiaries/export.csv")
                        .session(login(admin.getUsername())))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andExpect(header().string("Content-Disposition",
                        containsString("gsbms-beneficiaries.csv")))
                .andReturn();

        String csv = result.getResponse().getContentAsString();
        assertThat(csv).startsWith("\uFEFFBeneficiary Code,Full Name,District,State");
        assertThat(csv).contains("\"'=SUM(1,2), \"\"Kavya\"\"\"");
        assertThat(csv).contains("BEN-2026-7102,Arun Phase Ten,Chennai");
        assertThat(csv.split("\r\n")).hasSize(3);

        // The same filters as the register apply to the export.
        MvcResult filtered = mockMvc.perform(get("/api/reports/beneficiaries/export.csv")
                        .param("district", "Chennai")
                        .session(login(reports.getUsername())))
                .andExpect(status().isOk())
                .andReturn();
        String filteredCsv = filtered.getResponse().getContentAsString();
        assertThat(filteredCsv.split("\r\n")).hasSize(2);
        assertThat(filteredCsv).contains("Arun Phase Ten");
        assertThat(filteredCsv).doesNotContain("Kavya");
    }

    @Test
    @DisplayName("Register exports carry filters and are denied to non-report roles")
    void registerExportsRespectFiltersAndRoles() throws Exception {
        MockHttpSession adminSession = login(admin.getUsername());

        MvcResult applications = mockMvc.perform(get("/api/reports/applications/export.csv")
                        .param("status", "APPROVED").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition",
                        containsString("gsbms-applications.csv")))
                .andReturn();
        String applicationCsv = applications.getResponse().getContentAsString();
        assertThat(applicationCsv).contains(approvedClaim.getApplicationNo());
        assertThat(applicationCsv).doesNotContain(submittedClaim.getApplicationNo());

        MvcResult schemes = mockMvc.perform(get("/api/reports/schemes/export.csv")
                        .session(login(reports.getUsername())))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(schemes.getResponse().getContentAsString())
                .contains("SCH-2026-7101")
                .contains("2500.00");

        MvcResult disbursements = mockMvc.perform(get("/api/reports/disbursements/export.csv")
                        .param("status", "COMPLETED").session(adminSession))
                .andExpect(status().isOk())
                .andReturn();
        String disbursementCsv = disbursements.getResponse().getContentAsString();
        assertThat(disbursementCsv).contains(approvedClaim.getApplicationNo());
        assertThat(disbursementCsv).contains("2500.00");
        assertThat(disbursementCsv.split("\r\n")).hasSize(2);

        for (UserAccount staff : new UserAccount[]{verifier, officer, deo, pay, citizenOne}) {
            mockMvc.perform(get("/api/reports/applications/export.csv")
                            .session(login(staff.getUsername())))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get("/api/reports/beneficiaries/export.csv")
                            .session(login(staff.getUsername())))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get("/api/reports/schemes/export.csv")
                            .session(login(staff.getUsername())))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get("/api/reports/disbursements/export.csv")
                            .session(login(staff.getUsername())))
                    .andExpect(status().isForbidden());
        }
    }

    /* ------------------------------------------------------------------ */
    /* Helpers                                                             */
    /* ------------------------------------------------------------------ */

    private UserAccount createUser(Map<RoleCode, Role> roles, String username, String fullName,
                                   RoleCode role) {
        UserAccount account = new UserAccount(username, username + "@example.test",
                fixtureEncoder.encode(PASSWORD), fullName);
        account.addRole(roles.get(role));
        account.setPasswordChangedAt(Instant.now());
        return userAccountRepository.save(account);
    }

    private Beneficiary createBeneficiary(String code, String fullName, String district,
                                          BeneficiaryCategory category, UserAccount account) {
        Beneficiary beneficiary = new Beneficiary(code, fullName, LocalDate.of(1992, 4, 18));
        beneficiary.setUserAccount(account);
        beneficiary.setGender(Gender.FEMALE);
        beneficiary.setPhone("987651" + code.substring(code.length() - 4));
        beneficiary.setEmail(code.toLowerCase() + "@example.test");
        beneficiary.setAddressLine("24 Fictional Street");
        beneficiary.setDistrict(district);
        beneficiary.setState("Tamil Nadu");
        beneficiary.setPincode("625001");
        beneficiary.setAnnualIncome(new BigDecimal("180000.00"));
        beneficiary.setCategory(category);
        beneficiary.setOccupation("Weaver");
        beneficiary.setStatus(BeneficiaryStatus.ACTIVE);
        beneficiary.setCreatedBy(admin);
        return beneficiaryRepository.save(beneficiary);
    }

    private Scheme createScheme(String code, String name, SchemeStatus schemeStatus) {
        Scheme scheme = new Scheme(code, name);
        scheme.setDescription("Fictional scheme used by Phase 10 report tests.");
        scheme.setEligibilityCriteria("No eligibility rules are configured for this test scheme.");
        scheme.setBenefitDetails("A fixed fictional benefit.");
        scheme.setBenefitType(BenefitType.CASH);
        scheme.setDefaultBenefitAmount(new BigDecimal("5000.00"));
        scheme.setAllowsInstallments(true);
        scheme.setMaxInstallments(4);
        scheme.setApplicationOpenFrom(TODAY.minusDays(30));
        scheme.setApplicationOpenTo(TODAY.plusDays(30));
        scheme.setStatus(schemeStatus);
        scheme.setCreatedBy(admin);
        return schemeRepository.save(scheme);
    }

    private Application createApplication(Beneficiary beneficiary, Scheme scheme,
                                          ApplicationStatus applicationStatus,
                                          UserAccount assignedVerifier, UserAccount assignedOfficer,
                                          LocalDate createdOn, EligibilityResult eligibility) {
        Application application = new Application("APP-2026-P10-"
                + applicationSequence.incrementAndGet(), beneficiary, scheme);
        application.setStatus(applicationStatus);
        application.setEligibilityResult(eligibility);
        application.setBeneficiarySnapshot("{\"fullName\":\"" + beneficiary.getFullName() + "\"}");
        application.setAssignedVerifier(assignedVerifier);
        application.setAssignedOfficer(assignedOfficer);
        application.setCreatedAt(createdOn.atTime(12, 0).atZone(BUSINESS_ZONE).toInstant());
        return applicationRepository.save(application);
    }

    private void saveBenefit(Application application, int installmentNo, BigDecimal amount,
                             LocalDate date, PaymentStatus paymentStatus) {
        Benefit benefit = new Benefit(application, installmentNo, BenefitType.CASH, amount,
                date, pay);
        benefit.setPaymentStatus(paymentStatus);
        benefitRepository.save(benefit);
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
