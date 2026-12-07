package com.gsbms.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gsbms.domain.enums.ApplicationAction;
import com.gsbms.domain.enums.ApplicationStatus;
import com.gsbms.domain.enums.AuditAction;
import com.gsbms.domain.enums.BeneficiaryCategory;
import com.gsbms.domain.enums.BeneficiaryStatus;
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
import com.gsbms.repository.ApplicationHistoryRepository;
import com.gsbms.repository.ApplicationRepository;
import com.gsbms.repository.AuditEventRepository;
import com.gsbms.repository.BeneficiaryRepository;
import com.gsbms.repository.BenefitRepository;
import com.gsbms.repository.DocumentRepository;
import com.gsbms.repository.NotificationRepository;
import com.gsbms.repository.RoleRepository;
import com.gsbms.repository.SchemeRepository;
import com.gsbms.repository.SystemSettingRepository;
import com.gsbms.repository.UserAccountRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.EnumMap;
import java.util.LinkedHashMap;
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
 * Phase 9 integration tests: instalment recording, payment state transitions,
 * entitlement limits, role/ownership scoping, lifecycle guards, correction of
 * records, administrative closure, and the trail left behind by each action.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:gsbms_phase9;MODE=MySQL;"
                + "DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class DisbursementManagementTest {

    private static final String PASSWORD = "Password@2026";
    private static final LocalDate TODAY = LocalDate.now(ZoneOffset.UTC);

    private final BCryptPasswordEncoder fixtureEncoder = new BCryptPasswordEncoder(4);
    private final AtomicInteger schemeSequence = new AtomicInteger(9100);
    private final AtomicInteger applicationSequence = new AtomicInteger(5000);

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
    @Autowired
    private SystemSettingRepository systemSettingRepository;

    private Map<RoleCode, Role> roles;
    private UserAccount admin;
    private UserAccount deo;
    private UserAccount verifier;
    private UserAccount officer;
    private UserAccount officer2;
    private UserAccount reports;
    private UserAccount disbursementOfficer;
    private UserAccount beneficiaryUser1;
    private UserAccount beneficiaryUser2;
    private Beneficiary beneficiary1;
    private Beneficiary beneficiary2;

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
        systemSettingRepository.deleteAll();

        roles = new EnumMap<>(RoleCode.class);
        for (RoleCode code : RoleCode.values()) {
            roles.put(code, roleRepository.save(new Role(code, code.name(), code.name())));
        }

        admin = createUser("disb.admin", "Disbursement Admin", RoleCode.ADMINISTRATOR);
        deo = createUser("disb.deo", "Disbursement Data Entry", RoleCode.DATA_ENTRY_OPERATOR);
        verifier = createUser("disb.verifier", "Disbursement Verifier", RoleCode.VERIFIER);
        officer = createUser("disb.officer", "Disbursement Scheme Officer", RoleCode.SCHEME_OFFICER);
        officer2 = createUser("disb.officer2", "Other Scheme Officer", RoleCode.SCHEME_OFFICER);
        reports = createUser("disb.reports", "Disbursement Reports", RoleCode.REPORT_OFFICER);
        disbursementOfficer = createUser("disb.pay", "Disbursement Officer",
                RoleCode.DISBURSEMENT_OFFICER);
        beneficiaryUser1 = createUser("disb.citizen1", "Disbursement Citizen One",
                RoleCode.BENEFICIARY);
        beneficiaryUser2 = createUser("disb.citizen2", "Disbursement Citizen Two",
                RoleCode.BENEFICIARY);

        beneficiary1 = createBeneficiary("BEN-2026-9101", "Kavya Disbursement",
                beneficiaryUser1);
        beneficiary2 = createBeneficiary("BEN-2026-9102", "Arun Disbursement",
                beneficiaryUser2);
    }

    /* ------------------------------------------------------------------ */
    /* Recording and totals                                               */
    /* ------------------------------------------------------------------ */

    @Test
    @DisplayName("Instalments accumulate into partial and fully disbursed states")
    void instalmentsAccumulateIntoPartialAndCompletedStates() throws Exception {
        Scheme scheme = createScheme(true, 4, "10000.00");
        Application application = createApplication(beneficiary1, scheme,
                ApplicationStatus.PENDING_DISBURSEMENT, officer);
        MockHttpSession pay = login(disbursementOfficer.getUsername());

        mockMvc.perform(post("/api/applications/" + application.getId() + "/benefits")
                        .session(pay).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(record("2500.00", TODAY.minusDays(3), "COMPLETED",
                                "UPI-1001", "First instalment"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.installmentNo").value(1))
                .andExpect(jsonPath("$.amount").value(2500.00))
                .andExpect(jsonPath("$.paymentStatus").value("COMPLETED"))
                .andExpect(jsonPath("$.paymentReference").value("UPI-1001"))
                .andExpect(jsonPath("$.recordedByName").value("Disbursement Officer"));

        mockMvc.perform(get("/api/applications/" + application.getId())
                        .session(login(beneficiaryUser1.getUsername())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PARTIALLY_DISBURSED"))
                .andExpect(jsonPath("$.disbursement.entitlementConfigured").value(true))
                .andExpect(jsonPath("$.disbursement.allowsInstallments").value(true))
                .andExpect(jsonPath("$.disbursement.maxInstallments").value(4))
                .andExpect(jsonPath("$.disbursement.installmentCount").value(1))
                .andExpect(jsonPath("$.disbursement.nextInstallmentNo").value(2))
                .andExpect(jsonPath("$.disbursement.completedAmount").value(2500.00))
                .andExpect(jsonPath("$.disbursement.remainingAmount").value(7500.00))
                .andExpect(jsonPath("$.disbursement.remainingSchedulableAmount").value(7500.00))
                .andExpect(jsonPath("$.disbursement.canRecord").value(true))
                .andExpect(jsonPath("$.disbursement.fullyDisbursed").value(false))
                .andExpect(jsonPath("$.disbursement.records", hasSize(1)))
                .andExpect(jsonPath("$.disbursement.advisoryNote",
                        containsString("administrative records")))
                .andExpect(jsonPath("$.history[?(@.action == 'DISBURSEMENT_RECORDED')]").exists());

        for (int number = 2; number <= 4; number++) {
            mockMvc.perform(post("/api/applications/" + application.getId() + "/benefits")
                            .session(pay).with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json(record("2500.00", TODAY.minusDays(4 - number),
                                    "COMPLETED", "UPI-100" + number, "Instalment " + number))))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.installmentNo").value(number));
        }

        mockMvc.perform(get("/api/applications/" + application.getId()).session(pay))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DISBURSED"))
                .andExpect(jsonPath("$.disbursement.completedAmount").value(10000.00))
                .andExpect(jsonPath("$.disbursement.remainingAmount").value(0.00))
                .andExpect(jsonPath("$.disbursement.remainingSchedulableAmount").value(0.00))
                .andExpect(jsonPath("$.disbursement.fullyDisbursed").value(true))
                .andExpect(jsonPath("$.disbursement.canRecord").value(false))
                .andExpect(jsonPath("$.disbursement.installmentCount").value(4))
                .andExpect(jsonPath("$.disbursement.records[*].installmentNo")
                        .value(org.hamcrest.Matchers.contains(1, 2, 3, 4)));

        mockMvc.perform(get("/api/applications/" + application.getId() + "/benefits").session(pay))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(4))
                .andExpect(jsonPath("$[0].paymentStatus").value("COMPLETED"))
                .andExpect(jsonPath("$[3].installmentNo").value(4));

        assertThat(historyRepository.findTimeline(application.getId()).stream()
                .filter(entry -> entry.getAction() == ApplicationAction.DISBURSEMENT_RECORDED)
                .count()).isEqualTo(4);
        assertThat(auditEventRepository.findAll().stream()
                .filter(event -> event.getAction() == AuditAction.DISBURSEMENT_RECORDED)
                .count()).isEqualTo(4);
        assertThat(notificationRepository.findAll().stream()
                .filter(notification -> notification.getType()
                        == NotificationType.DISBURSEMENT_RECORDED)
                .count()).isEqualTo(4);
    }

    @Test
    @DisplayName("A single-payment scheme completes and refuses another instalment")
    void singlePaymentSchemeCompletesAndRejectsFurtherInstalments() throws Exception {
        Scheme scheme = createScheme(false, 1, "5000.00");
        Application application = createApplication(beneficiary1, scheme,
                ApplicationStatus.PENDING_DISBURSEMENT, null);
        MockHttpSession pay = login(disbursementOfficer.getUsername());

        mockMvc.perform(post("/api/applications/" + application.getId() + "/benefits")
                        .session(pay).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(record("5000.00", TODAY.minusDays(1), "COMPLETED",
                                null, null))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.benefitType").value("CASH"));

        mockMvc.perform(get("/api/applications/" + application.getId()).session(pay))
                .andExpect(jsonPath("$.status").value("DISBURSED"))
                .andExpect(jsonPath("$.disbursement.allowsInstallments").value(false))
                .andExpect(jsonPath("$.disbursement.maxInstallments").value(1))
                .andExpect(jsonPath("$.disbursement.fullyDisbursed").value(true));

        mockMvc.perform(post("/api/applications/" + application.getId() + "/benefits")
                        .session(pay).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(record("1.00", TODAY.minusDays(1), "COMPLETED",
                                null, null))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATE_TRANSITION"))
                .andExpect(jsonPath("$.message", containsString("DISBURSED")));

        // While a payment is still pending the application stays open, so the
        // single-instalment limit is the guard that rejects a second record.
        Application pendingPayment = createApplication(beneficiary1, scheme,
                ApplicationStatus.PENDING_DISBURSEMENT, null);
        mockMvc.perform(post("/api/applications/" + pendingPayment.getId() + "/benefits")
                        .session(pay).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(record("5000.00", TODAY.plusDays(3), "PENDING",
                                null, null))))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/applications/" + pendingPayment.getId() + "/benefits")
                        .session(pay).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(record("1.00", TODAY.minusDays(1), "COMPLETED",
                                null, null))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INSTALLMENT_LIMIT_REACHED"));
    }

    @Test
    @DisplayName("An instalment limit caps the number of records on a scheme")
    void installmentLimitCapsRecords() throws Exception {
        Scheme scheme = createScheme(true, 2, "10000.00");
        Application application = createApplication(beneficiary1, scheme,
                ApplicationStatus.PENDING_DISBURSEMENT, null);
        MockHttpSession pay = login(disbursementOfficer.getUsername());

        for (int number = 1; number <= 2; number++) {
            mockMvc.perform(post("/api/applications/" + application.getId() + "/benefits")
                            .session(pay).with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json(record("3000.00", TODAY.minusDays(1), "COMPLETED",
                                    null, null))))
                    .andExpect(status().isCreated());
        }
        mockMvc.perform(post("/api/applications/" + application.getId() + "/benefits")
                        .session(pay).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(record("1000.00", TODAY.minusDays(1), "COMPLETED",
                                null, null))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INSTALLMENT_LIMIT_REACHED"))
                .andExpect(jsonPath("$.message", containsString("2 instalments")));
    }

    @Test
    @DisplayName("Pending and partial payments advance the lifecycle only when they represent money")
    void pendingPaymentsKeepApplicationAwaitingDisbursement() throws Exception {
        Scheme single = createScheme(false, 1, "5000.00");
        Application application = createApplication(beneficiary1, single,
                ApplicationStatus.PENDING_DISBURSEMENT, null);
        MockHttpSession pay = login(disbursementOfficer.getUsername());

        // A pending payment may carry a future value date and must not mark the claim paid.
        MvcResult created = mockMvc.perform(post("/api/applications/"
                                + application.getId() + "/benefits")
                        .session(pay).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(record("5000.00", TODAY.plusDays(4), "PENDING",
                                "NEFT-2001", "Awaiting bank confirmation"))))
                .andExpect(status().isCreated())
                .andReturn();
        long benefitId = readId(created);

        mockMvc.perform(get("/api/applications/" + application.getId()).session(pay))
                .andExpect(jsonPath("$.status").value("PENDING_DISBURSEMENT"))
                .andExpect(jsonPath("$.disbursement.pendingAmount").value(5000.00))
                .andExpect(jsonPath("$.disbursement.completedAmount").value(0.00))
                .andExpect(jsonPath("$.disbursement.fullyDisbursed").value(false))
                .andExpect(jsonPath("$.disbursement.canRecord").value(false));

        mockMvc.perform(patch("/api/benefits/" + benefitId).session(pay).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("paymentStatus", "COMPLETED",
                                "disbursementDate", TODAY.minusDays(1).toString()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paymentStatus").value("COMPLETED"));

        mockMvc.perform(get("/api/applications/" + application.getId()).session(pay))
                .andExpect(jsonPath("$.status").value("DISBURSED"))
                .andExpect(jsonPath("$.disbursement.completedAmount").value(5000.00))
                .andExpect(jsonPath("$.disbursement.fullyDisbursed").value(true));

        // An instalment scheme shows partial progress once money has moved.
        Scheme instalments = createScheme(true, 4, "10000.00");
        Application second = createApplication(beneficiary1, instalments,
                ApplicationStatus.PENDING_DISBURSEMENT, null);
        mockMvc.perform(post("/api/applications/" + second.getId() + "/benefits")
                        .session(pay).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(record("2500.00", TODAY.plusDays(6), "PENDING",
                                null, null))))
                .andExpect(status().isCreated());
        mockMvc.perform(get("/api/applications/" + second.getId()).session(pay))
                .andExpect(jsonPath("$.status").value("PENDING_DISBURSEMENT"))
                .andExpect(jsonPath("$.disbursement.canRecord").value(true));
    }

    @Test
    @DisplayName("Amounts are validated against the scheme entitlement")
    void amountsAreValidatedAgainstEntitlement() throws Exception {
        Scheme scheme = createScheme(true, 4, "10000.00");
        Application application = createApplication(beneficiary1, scheme,
                ApplicationStatus.PENDING_DISBURSEMENT, null);
        MockHttpSession pay = login(disbursementOfficer.getUsername());
        long id = application.getId();

        mockMvc.perform(post("/api/applications/" + id + "/benefits").session(pay).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(record("6000.00", TODAY.minusDays(1), "COMPLETED",
                                null, null))))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/applications/" + id + "/benefits").session(pay).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(record("6000.00", TODAY.minusDays(1), "COMPLETED",
                                null, null))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DISBURSEMENT_EXCEEDS_ENTITLEMENT"))
                .andExpect(jsonPath("$.message", containsString("INR 4000.00")))
                .andExpect(jsonPath("$.message", containsString("remains available")));

        mockMvc.perform(post("/api/applications/" + id + "/benefits").session(pay).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(record("4000.00", TODAY.minusDays(1), "COMPLETED",
                                null, null))))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/applications/" + id + "/benefits").session(pay).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(record("1.00", TODAY.minusDays(1), "COMPLETED",
                                null, null))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATE_TRANSITION"))
                .andExpect(jsonPath("$.message", containsString("DISBURSED")));

        mockMvc.perform(get("/api/applications/" + id).session(pay))
                .andExpect(jsonPath("$.status").value("DISBURSED"))
                .andExpect(jsonPath("$.disbursement.completedAmount").value(10000.00));
    }

    @Test
    @DisplayName("Payment dates, amounts and required fields are validated")
    void paymentInputsAreValidated() throws Exception {
        Scheme scheme = createScheme(true, 4, "10000.00");
        Application application = createApplication(beneficiary1, scheme,
                ApplicationStatus.PENDING_DISBURSEMENT, null);
        MockHttpSession pay = login(disbursementOfficer.getUsername());
        long id = application.getId();

        mockMvc.perform(post("/api/applications/" + id + "/benefits").session(pay).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(record("2500.00", TODAY.plusDays(3), "COMPLETED",
                                null, null))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("FUTURE_PAYMENT_DATE"));

        mockMvc.perform(post("/api/applications/" + id + "/benefits").session(pay).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(record("2500.00", TODAY.plusDays(3), "PARTIAL",
                                null, null))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("FUTURE_PAYMENT_DATE"));

        mockMvc.perform(post("/api/applications/" + id + "/benefits").session(pay).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(record("0.00", TODAY.minusDays(1), "COMPLETED",
                                null, null))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        mockMvc.perform(post("/api/applications/" + id + "/benefits").session(pay).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(record("10.001", TODAY.minusDays(1), "COMPLETED",
                                null, null))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        Map<String, Object> missingStatus = new LinkedHashMap<>();
        missingStatus.put("amount", "2500.00");
        missingStatus.put("disbursementDate", TODAY.minusDays(1).toString());
        mockMvc.perform(post("/api/applications/" + id + "/benefits").session(pay).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(missingStatus)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        Map<String, Object> missingDate = new LinkedHashMap<>();
        missingDate.put("amount", "2500.00");
        missingDate.put("paymentStatus", "COMPLETED");
        mockMvc.perform(post("/api/applications/" + id + "/benefits").session(pay).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(missingDate)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        mockMvc.perform(post("/api/applications/" + id + "/benefits").session(pay).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(record("2500.00", TODAY.plusDays(3), "PENDING",
                                null, null))))
                .andExpect(status().isCreated());
    }

    @Test
    @DisplayName("Correcting an instalment validates the change and recalculates the lifecycle")
    void correctingAnInstalmentRecalculatesLifecycle() throws Exception {
        Scheme scheme = createScheme(true, 4, "10000.00");
        Application application = createApplication(beneficiary1, scheme,
                ApplicationStatus.PENDING_DISBURSEMENT, null);
        MockHttpSession pay = login(disbursementOfficer.getUsername());
        long id = application.getId();

        MvcResult created = mockMvc.perform(post("/api/applications/" + id + "/benefits")
                        .session(pay).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(record("4000.00", TODAY.plusDays(2), "PENDING",
                                "REF-3001", "Cheque queued"))))
                .andExpect(status().isCreated())
                .andReturn();
        long benefitId = readId(created);

        // A completed payment cannot keep a future date.
        mockMvc.perform(patch("/api/benefits/" + benefitId).session(pay).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("paymentStatus", "COMPLETED"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("FUTURE_PAYMENT_DATE"));

        mockMvc.perform(patch("/api/benefits/" + benefitId).session(pay).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("paymentStatus", "COMPLETED",
                                "disbursementDate", TODAY.minusDays(1).toString(),
                                "remarks", "Cheque cleared"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paymentStatus").value("COMPLETED"))
                .andExpect(jsonPath("$.remarks").value("Cheque cleared"));

        mockMvc.perform(get("/api/applications/" + id).session(pay))
                .andExpect(jsonPath("$.status").value("PARTIALLY_DISBURSED"))
                .andExpect(jsonPath("$.disbursement.completedAmount").value(4000.00));

        mockMvc.perform(patch("/api/benefits/" + benefitId).session(pay).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("amount", "4000.00", "paymentStatus", "COMPLETED"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("NO_CHANGES"));

        mockMvc.perform(patch("/api/benefits/" + benefitId).session(pay).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("amount", "12000.00"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DISBURSEMENT_EXCEEDS_ENTITLEMENT"));

        mockMvc.perform(patch("/api/benefits/" + benefitId).session(pay).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("amount", "9999.00", "benefitType", "KIT"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.amount").value(9999.00))
                .andExpect(jsonPath("$.benefitType").value("KIT"));

        mockMvc.perform(get("/api/applications/" + id).session(pay))
                .andExpect(jsonPath("$.disbursement.completedAmount").value(9999.00))
                .andExpect(jsonPath("$.disbursement.remainingAmount").value(1.00))
                .andExpect(jsonPath("$.disbursement.fullyDisbursed").value(false));

        assertThat(historyRepository.findTimeline(id).stream()
                .filter(entry -> entry.getAction() == ApplicationAction.DISBURSEMENT_UPDATED)
                .count()).isEqualTo(2);
        assertThat(auditEventRepository.findAll().stream()
                .filter(event -> event.getAction() == AuditAction.DISBURSEMENT_UPDATED)
                .count()).isEqualTo(2);
        assertThat(notificationRepository.findAll().stream()
                .filter(notification -> "Disbursement updated".equals(notification.getTitle()))
                .count()).isEqualTo(2);
    }

    @Test
    @DisplayName("A scheme must have a positive configured entitlement before anything is recorded")
    void entitlementMustBeConfigured() throws Exception {
        Scheme unconfigured = createScheme(false, 1, null);
        Scheme zero = createScheme(false, 1, "0.00");
        MockHttpSession pay = login(disbursementOfficer.getUsername());

        for (Scheme scheme : new Scheme[]{unconfigured, zero}) {
            Application application = createApplication(beneficiary1, scheme,
                    ApplicationStatus.PENDING_DISBURSEMENT, null);
            mockMvc.perform(post("/api/applications/" + application.getId() + "/benefits")
                            .session(pay).with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json(record("500.00", TODAY.minusDays(1), "COMPLETED",
                                    null, null))))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("SCHEME_ENTITLEMENT_NOT_CONFIGURED"));

            mockMvc.perform(get("/api/applications/" + application.getId()).session(pay))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.disbursement.entitlementConfigured").value(false))
                    .andExpect(jsonPath("$.disbursement.canRecord").value(false))
                    .andExpect(jsonPath("$.disbursement.installmentCount").value(0));
        }
    }

    /* ------------------------------------------------------------------ */
    /* Authorization and lifecycle                                        */
    /* ------------------------------------------------------------------ */

    @Test
    @DisplayName("Only a disbursement officer may record or correct disbursements")
    void onlyDisbursementOfficerMayWrite() throws Exception {
        Scheme scheme = createScheme(true, 4, "10000.00");
        Application application = createApplication(beneficiary1, scheme,
                ApplicationStatus.PENDING_DISBURSEMENT, null);
        long id = application.getId();
        Map<String, Object> body = record("2500.00", TODAY.minusDays(1), "COMPLETED",
                null, null);

        for (UserAccount staff : new UserAccount[]{admin, deo, verifier, officer, reports,
                beneficiaryUser1}) {
            mockMvc.perform(post("/api/applications/" + id + "/benefits")
                            .session(login(staff.getUsername())).with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json(body)))
                    .andExpect(status().isForbidden());
        }

        MvcResult created = mockMvc.perform(post("/api/applications/" + id + "/benefits")
                        .session(login(disbursementOfficer.getUsername())).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(body)))
                .andExpect(status().isCreated())
                .andReturn();
        long benefitId = readId(created);

        for (UserAccount staff : new UserAccount[]{admin, reports, beneficiaryUser1}) {
            mockMvc.perform(patch("/api/benefits/" + benefitId)
                            .session(login(staff.getUsername())).with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json(Map.of("remarks", "Trying to edit"))))
                    .andExpect(status().isForbidden());
        }

        mockMvc.perform(patch("/api/benefits/" + benefitId)
                        .session(login(disbursementOfficer.getUsername())).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("remarks", "Confirmed by officer"))))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("Only approved or already disbursing applications may receive money")
    void lifecycleGuardsProtectApprovedState() throws Exception {
        Scheme scheme = createScheme(true, 4, "10000.00");
        MockHttpSession pay = login(disbursementOfficer.getUsername());
        Map<String, Object> body = record("1000.00", TODAY.minusDays(1), "COMPLETED",
                null, null);

        ApplicationStatus[] blocked = {
                ApplicationStatus.DRAFT,
                ApplicationStatus.SUBMITTED,
                ApplicationStatus.UNDER_VERIFICATION,
                ApplicationStatus.NEEDS_CORRECTION,
                ApplicationStatus.VERIFIED,
                ApplicationStatus.UNDER_REVIEW,
                ApplicationStatus.REJECTED,
                ApplicationStatus.DISBURSED,
                ApplicationStatus.CLOSED,
                ApplicationStatus.WITHDRAWN,
                ApplicationStatus.CANCELLED
        };
        for (ApplicationStatus status : blocked) {
            Application application = createApplication(beneficiary1, scheme, status, null);
            mockMvc.perform(post("/api/applications/" + application.getId() + "/benefits")
                            .session(pay).with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json(body)))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("INVALID_STATE_TRANSITION"))
                    .andExpect(jsonPath("$.message", containsString(status.name())));
        }

        // Historical seeded rows may still be APPROVED; they are disbursable.
        Application approved = createApplication(beneficiary1, scheme,
                ApplicationStatus.APPROVED, null);
        mockMvc.perform(post("/api/applications/" + approved.getId() + "/benefits")
                        .session(pay).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(body)))
                .andExpect(status().isCreated());
        mockMvc.perform(get("/api/applications/" + approved.getId()).session(pay))
                .andExpect(jsonPath("$.status").value("PARTIALLY_DISBURSED"));
    }

    @Test
    @DisplayName("Disbursement reads are limited to the owner, administrators, reports and assigned staff")
    void readsAreScopedByRoleAndOwnership() throws Exception {
        Scheme scheme = createScheme(true, 4, "10000.00");
        Application application = createApplication(beneficiary1, scheme,
                ApplicationStatus.PENDING_DISBURSEMENT, officer);
        long id = application.getId();

        for (UserAccount allowed : new UserAccount[]{admin, reports, disbursementOfficer,
                officer, beneficiaryUser1}) {
            mockMvc.perform(get("/api/applications/" + id + "/benefits")
                            .session(login(allowed.getUsername())))
                    .andExpect(status().isOk());
        }
        for (UserAccount denied : new UserAccount[]{deo, verifier, officer2, beneficiaryUser2}) {
            mockMvc.perform(get("/api/applications/" + id + "/benefits")
                            .session(login(denied.getUsername())))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("DISBURSEMENT_FORBIDDEN"));
        }

        mockMvc.perform(get("/api/applications/" + id)
                        .session(login(beneficiaryUser1.getUsername())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.disbursement.applicationId").value(id));
        mockMvc.perform(get("/api/applications/" + id).session(login(admin.getUsername())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.disbursement.applicationId").value(id));
        mockMvc.perform(get("/api/applications/" + id).session(login(deo.getUsername())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.disbursement").doesNotExist());
        mockMvc.perform(get("/api/applications/" + id)
                        .session(login(disbursementOfficer.getUsername())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.disbursement.applicationId").value(id));

        // Unapproved work is not visible to disbursement staff at all.
        Application draft = createApplication(beneficiary1, scheme, ApplicationStatus.DRAFT, null);
        mockMvc.perform(get("/api/applications/" + draft.getId() + "/benefits")
                        .session(login(disbursementOfficer.getUsername())))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/applications/" + draft.getId())
                        .session(login(disbursementOfficer.getUsername())))
                .andExpect(status().isForbidden());

        // Closed claims keep a readable history for the payment team.
        Application closed = createApplication(beneficiary1, scheme,
                ApplicationStatus.CLOSED, null);
        mockMvc.perform(get("/api/applications/" + closed.getId() + "/benefits")
                        .session(login(disbursementOfficer.getUsername())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    @DisplayName("Administrative closure is limited to finished claims and freezes disbursements")
    void closeRulesProtectFinalisedClaims() throws Exception {
        Scheme scheme = createScheme(false, 1, "5000.00");
        Application application = createApplication(beneficiary1, scheme,
                ApplicationStatus.PENDING_DISBURSEMENT, null);
        MockHttpSession pay = login(disbursementOfficer.getUsername());
        MockHttpSession adminSession = login(admin.getUsername());

        MvcResult created = mockMvc.perform(post("/api/applications/"
                                + application.getId() + "/benefits")
                        .session(pay).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(record("5000.00", TODAY.minusDays(1), "COMPLETED",
                                "TXN-4001", "Paid in full"))))
                .andExpect(status().isCreated())
                .andReturn();
        long benefitId = readId(created);

        // Only an administrator may close, and not before the claim is finished.
        for (UserAccount staff : new UserAccount[]{reports, officer, disbursementOfficer,
                beneficiaryUser1}) {
            mockMvc.perform(post("/api/applications/" + application.getId() + "/close")
                            .session(login(staff.getUsername())).with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json(Map.of("reason", "Trying to close"))))
                    .andExpect(status().isForbidden());
        }

        Application pending = createApplication(beneficiary1, scheme,
                ApplicationStatus.PENDING_DISBURSEMENT, null);
        mockMvc.perform(post("/api/applications/" + pending.getId() + "/close")
                        .session(adminSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("reason", "Closing active work"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATE_TRANSITION"));

        mockMvc.perform(post("/api/applications/" + application.getId() + "/close")
                        .session(adminSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("reason", "Payment completed and file archived"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CLOSED"))
                .andExpect(jsonPath("$.history[?(@.action == 'CLOSED')].remarks")
                        .value(org.hamcrest.Matchers.hasItem(
                                "Payment completed and file archived")));

        mockMvc.perform(post("/api/applications/" + application.getId() + "/close")
                        .session(adminSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("reason", "Closing twice"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("APPLICATION_ALREADY_CLOSED"));

        mockMvc.perform(post("/api/applications/" + application.getId() + "/benefits")
                        .session(pay).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(record("1.00", TODAY.minusDays(1), "COMPLETED",
                                null, null))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATE_TRANSITION"));

        mockMvc.perform(patch("/api/benefits/" + benefitId).session(pay).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("remarks", "Correction after closure"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("APPLICATION_CLOSED"));

        // Terminal decisions may also be archived.
        Application rejected = createApplication(beneficiary1, scheme,
                ApplicationStatus.REJECTED, null);
        mockMvc.perform(post("/api/applications/" + rejected.getId() + "/close")
                        .session(adminSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("reason", "Rejected claim archived"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CLOSED"));

        assertThat(notificationRepository.findAll().stream()
                .filter(notification -> "Application closed".equals(notification.getTitle()))
                .count()).isEqualTo(2);
    }

    /* ------------------------------------------------------------------ */
    /* End to end                                                        */
    /* ------------------------------------------------------------------ */

    @Test
    @DisplayName("An approved application reaches the payment queue and completes end to end")
    void approvedApplicationReachesDisbursementQueue() throws Exception {
        Scheme scheme = createScheme(false, 1, "5000.00");
        MockHttpSession citizen = login(beneficiaryUser1.getUsername());

        MvcResult created = mockMvc.perform(post("/api/applications")
                        .session(citizen).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("schemeId", scheme.getId()))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.disbursement.entitlementConfigured").value(true))
                .andExpect(jsonPath("$.disbursement.canRecord").value(false))
                .andReturn();
        long id = readId(created);

        mockMvc.perform(post("/api/applications/" + id + "/submit")
                        .session(citizen).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUBMITTED"));

        MockHttpSession verifierSession = login(verifier.getUsername());
        mockMvc.perform(post("/api/applications/" + id + "/claim-verification")
                        .session(verifierSession).with(csrf()))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/applications/" + id + "/verification")
                        .session(verifierSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("outcome", "COMPLETE",
                                "remarks", "All details verified."))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("VERIFIED"));

        MockHttpSession officerSession = login(officer.getUsername());
        mockMvc.perform(post("/api/applications/" + id + "/claim-review")
                        .session(officerSession).with(csrf()))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/applications/" + id + "/decision")
                        .session(officerSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("decision", "APPROVE",
                                "remarks", "Approved for the fixed benefit."))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING_DISBURSEMENT"));

        MockHttpSession pay = login(disbursementOfficer.getUsername());
        mockMvc.perform(get("/api/applications")
                        .session(pay)
                        .param("status", "PENDING_DISBURSEMENT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.id == " + id + ")]").exists());

        mockMvc.perform(post("/api/applications/" + id + "/benefits")
                        .session(pay).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(record("5000.00", TODAY.minusDays(1), "COMPLETED",
                                "IMPS-5001", "Final payment"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.installmentNo").value(1));

        mockMvc.perform(get("/api/applications/" + id).session(citizen))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DISBURSED"))
                .andExpect(jsonPath("$.disbursement.fullyDisbursed").value(true))
                .andExpect(jsonPath("$.disbursement.completedAmount").value(5000.00))
                .andExpect(jsonPath("$.disbursement.records[0].paymentReference")
                        .value("IMPS-5001"));

        assertThat(notificationRepository.findAll().stream()
                .anyMatch(notification -> notification.getType()
                        == NotificationType.DISBURSEMENT_RECORDED
                        && Long.valueOf(id).equals(notification.getRelatedEntityId()))).isTrue();
    }

    /* ------------------------------------------------------------------ */
    /* Helpers                                                            */
    /* ------------------------------------------------------------------ */

    private static Map<String, Object> record(String amount, LocalDate date, String status,
                                              String reference, String remarks) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("amount", amount);
        body.put("disbursementDate", date.toString());
        body.put("paymentStatus", status);
        if (reference != null) {
            body.put("paymentReference", reference);
        }
        if (remarks != null) {
            body.put("remarks", remarks);
        }
        return body;
    }

    private long readId(MvcResult result) throws Exception {
        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        return body.get("id").asLong();
    }

    private MockHttpSession login(String username) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", username, "password", PASSWORD))))
                .andExpect(status().isOk())
                .andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    private UserAccount createUser(String username, String fullName, RoleCode role) {
        UserAccount account = new UserAccount(username, username + "@example.test",
                fixtureEncoder.encode(PASSWORD), fullName);
        account.addRole(roles.get(role));
        account.setPasswordChangedAt(Instant.now());
        return userAccountRepository.save(account);
    }

    private Beneficiary createBeneficiary(String code, String fullName, UserAccount account) {
        Beneficiary beneficiary = new Beneficiary(code, fullName, LocalDate.of(1991, 6, 12));
        beneficiary.setUserAccount(account);
        beneficiary.setGender(Gender.FEMALE);
        beneficiary.setPhone("987650" + code.substring(code.length() - 4));
        beneficiary.setEmail(code.toLowerCase() + "@example.test");
        beneficiary.setAddressLine("18 Fictional Road");
        beneficiary.setDistrict("Madurai");
        beneficiary.setState("Tamil Nadu");
        beneficiary.setPincode("625001");
        beneficiary.setAnnualIncome(new BigDecimal("190000.00"));
        beneficiary.setCategory(BeneficiaryCategory.OBC);
        beneficiary.setOccupation("Tailor");
        beneficiary.setStatus(BeneficiaryStatus.ACTIVE);
        beneficiary.setCreatedBy(admin);
        return beneficiaryRepository.save(beneficiary);
    }

    private Scheme createScheme(boolean allowsInstallments, int maxInstallments,
                                String entitlement) {
        int sequence = schemeSequence.incrementAndGet();
        Scheme scheme = new Scheme("SCH-2026-" + sequence, "Disbursement Scheme " + sequence);
        scheme.setDescription("Fictional scheme used by disbursement integration tests.");
        scheme.setEligibilityCriteria("No conditions are configured for this test scheme.");
        scheme.setBenefitDetails("A fixed benefit paid in the configured number of instalments.");
        scheme.setBenefitType(BenefitType.CASH);
        scheme.setDefaultBenefitAmount(entitlement == null ? null : new BigDecimal(entitlement));
        scheme.setAllowsInstallments(allowsInstallments);
        scheme.setMaxInstallments(maxInstallments);
        scheme.setApplicationOpenFrom(TODAY.minusDays(10));
        scheme.setApplicationOpenTo(TODAY.plusDays(10));
        scheme.setStatus(SchemeStatus.ACTIVE);
        scheme.setCreatedBy(admin);
        return schemeRepository.save(scheme);
    }

    private Application createApplication(Beneficiary beneficiary, Scheme scheme,
                                          ApplicationStatus applicationStatus,
                                          UserAccount assignedOfficer) {
        Application application = new Application("APP-2026-P9-"
                + applicationSequence.incrementAndGet(), beneficiary, scheme);
        application.setStatus(applicationStatus);
        application.setBeneficiarySnapshot("{\"fullName\":\"" + beneficiary.getFullName() + "\"}");
        application.setAssignedOfficer(assignedOfficer);
        return applicationRepository.save(application);
    }

    private String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }
}
