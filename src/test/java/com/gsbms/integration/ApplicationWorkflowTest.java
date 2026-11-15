package com.gsbms.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
import com.gsbms.domain.enums.DocumentTypeCode;
import com.gsbms.domain.enums.EligibilityResult;
import com.gsbms.domain.enums.Gender;
import com.gsbms.domain.enums.NotificationType;
import com.gsbms.domain.enums.RoleCode;
import com.gsbms.domain.enums.RuleField;
import com.gsbms.domain.enums.RuleOperator;
import com.gsbms.domain.enums.SchemeStatus;
import com.gsbms.entity.Application;
import com.gsbms.entity.Beneficiary;
import com.gsbms.entity.Role;
import com.gsbms.entity.Scheme;
import com.gsbms.entity.SchemeEligibilityRule;
import com.gsbms.entity.SchemeRequiredDocument;
import com.gsbms.entity.UserAccount;
import com.gsbms.repository.ApplicationHistoryRepository;
import com.gsbms.repository.ApplicationRepository;
import com.gsbms.repository.AuditEventRepository;
import com.gsbms.repository.BeneficiaryRepository;
import com.gsbms.repository.DocumentRepository;
import com.gsbms.repository.NotificationRepository;
import com.gsbms.repository.RoleRepository;
import com.gsbms.repository.SchemeRepository;
import com.gsbms.repository.SystemSettingRepository;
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
 * Phase 6 integration tests: draft creation, duplicate guard, submission
 * guards, role and ownership scoping, verifier/officer claims, the correction
 * cycle, decisions, history, notifications and audit coverage.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:gsbms_phase6;MODE=MySQL;"
                + "DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ApplicationWorkflowTest {

    private static final String PASSWORD = "Password@2026";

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
    private BeneficiaryRepository beneficiaryRepository;
    @Autowired
    private SchemeRepository schemeRepository;
    @Autowired
    private ApplicationRepository applicationRepository;
    @Autowired
    private ApplicationHistoryRepository historyRepository;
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
    private UserAccount deo2;
    private UserAccount verifier;
    private UserAccount verifier2;
    private UserAccount officer;
    private UserAccount officer2;
    private UserAccount reports;
    private UserAccount beneficiaryUser1;
    private UserAccount beneficiaryUser2;
    private Beneficiary beneficiary1;
    private Beneficiary beneficiary2;
    private Scheme scheme1;
    private Scheme scheme2;
    private Scheme scheme3;
    private Scheme documentScheme;
    private Scheme draftScheme;

    @BeforeEach
    void setUp() {
        auditEventRepository.deleteAll();
        notificationRepository.deleteAll();
        documentRepository.deleteAll();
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

        admin = createUser("flow.admin", "Flow Admin", RoleCode.ADMINISTRATOR);
        deo = createUser("flow.deo", "Flow Data Entry", RoleCode.DATA_ENTRY_OPERATOR);
        deo2 = createUser("flow.deo2", "Flow Data Entry Two", RoleCode.DATA_ENTRY_OPERATOR);
        verifier = createUser("flow.verifier", "Flow Verifier", RoleCode.VERIFIER);
        verifier2 = createUser("flow.verifier2", "Flow Verifier Two", RoleCode.VERIFIER);
        officer = createUser("flow.officer", "Flow Officer", RoleCode.SCHEME_OFFICER);
        officer2 = createUser("flow.officer2", "Flow Officer Two", RoleCode.SCHEME_OFFICER);
        reports = createUser("flow.reports", "Flow Reports", RoleCode.REPORT_OFFICER);
        beneficiaryUser1 = createUser("flow.citizen1", "Flow Citizen One", RoleCode.BENEFICIARY);
        beneficiaryUser2 = createUser("flow.citizen2", "Flow Citizen Two", RoleCode.BENEFICIARY);

        beneficiary1 = createBeneficiary("BEN-2026-7001", "Ananya Flow", beneficiaryUser1);
        beneficiary2 = createBeneficiary("BEN-2026-7002", "Vikram Flow", beneficiaryUser2);

        scheme1 = createScheme("SCH-2026-7001", "Flow Support One", SchemeStatus.ACTIVE);
        scheme2 = createScheme("SCH-2026-7002", "Flow Support Two", SchemeStatus.ACTIVE);
        scheme3 = createScheme("SCH-2026-7003", "Flow Support Three", SchemeStatus.ACTIVE);
        documentScheme = createScheme("SCH-2026-7004", "Flow Document Scheme",
                SchemeStatus.ACTIVE);
        documentScheme.addRequiredDocument(new SchemeRequiredDocument(
                DocumentTypeCode.IDENTITY_PROOF, "Photo identity", true, 1));
        documentScheme.addRequiredDocument(new SchemeRequiredDocument(
                DocumentTypeCode.BANK_PASSBOOK, "Bank passbook", true, 2));
        documentScheme = schemeRepository.save(documentScheme);
        draftScheme = createScheme("SCH-2026-7005", "Flow Draft Scheme", SchemeStatus.DRAFT);
    }

    @Test
    @DisplayName("A beneficiary creates and submits an application and sees a complete timeline")
    void beneficiaryCreatesAndSubmits() throws Exception {
        MockHttpSession session = login(beneficiaryUser1.getUsername());

        MvcResult created = mockMvc.perform(post("/api/applications").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("schemeId", scheme1.getId()))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.applicationNo").value(
                        org.hamcrest.Matchers.startsWith("APP-")))
                .andExpect(jsonPath("$.beneficiary.beneficiaryCode").value("BEN-2026-7001"))
                .andExpect(jsonPath("$.scheme.schemeCode").value("SCH-2026-7001"))
                .andExpect(jsonPath("$.eligibilityResult").value("ELIGIBLE"))
                .andExpect(jsonPath("$.eligibilityDetails.rulesEvaluated").value(0))
                .andExpect(jsonPath("$.beneficiarySnapshot.fullName").value("Ananya Flow"))
                .andReturn();
        long id = readId(created);

        mockMvc.perform(post("/api/applications/" + id + "/submit").session(session).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.submittedAt").isNotEmpty());

        mockMvc.perform(get("/api/applications/" + id + "/history").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(4))
                .andExpect(jsonPath("$[0].action").value("CREATED"))
                .andExpect(jsonPath("$[1].action").value("ELIGIBILITY_CHECKED"))
                .andExpect(jsonPath("$[2].action").value("ELIGIBILITY_CHECKED"))
                .andExpect(jsonPath("$[3].action").value("SUBMITTED"))
                .andExpect(jsonPath("$[3].fromStatus").value("DRAFT"))
                .andExpect(jsonPath("$[3].toStatus").value("SUBMITTED"))
                .andExpect(jsonPath("$[3].actorRole").value("BENEFICIARY"));

        assertThat(auditEventRepository.findAll()).anyMatch(event ->
                event.getAction() == AuditAction.APPLICATION_CREATED);
        assertThat(auditEventRepository.findAll()).anyMatch(event ->
                event.getAction() == AuditAction.APPLICATION_SUBMITTED);
        assertThat(notificationRepository.findAll()).anyMatch(notification ->
                notification.getType() == NotificationType.APPLICATION_SUBMITTED
                        && notification.getUserAccount().getId()
                        .equals(beneficiaryUser1.getId()));
    }

    @Test
    @DisplayName("Beneficiaries can neither apply for nor read another citizen's application")
    void beneficiaryIdorIsBlocked() throws Exception {
        MockHttpSession first = login(beneficiaryUser1.getUsername());
        Application other = createApplication("APP-2026-900002", beneficiary2, scheme1,
                ApplicationStatus.SUBMITTED, null, null);

        mockMvc.perform(post("/api/applications").session(first).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("schemeId", scheme2.getId(),
                                "beneficiaryId", beneficiary2.getId()))))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/applications/" + other.getId()).session(first))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("APPLICATION_FORBIDDEN"));

        mockMvc.perform(get("/api/applications/" + other.getId() + "/history").session(first))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/applications").session(first))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));

        Application own = createApplication("APP-2026-900003", beneficiary1, scheme3,
                ApplicationStatus.DRAFT, null, null);
        mockMvc.perform(get("/api/applications").session(first))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(own.getId()));
    }

    @Test
    @DisplayName("Only one live application per beneficiary and scheme is allowed")
    void duplicateLiveApplicationIsBlocked() throws Exception {
        MockHttpSession session = login(beneficiaryUser1.getUsername());

        MvcResult created = mockMvc.perform(post("/api/applications").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("schemeId", scheme1.getId()))))
                .andExpect(status().isCreated())
                .andReturn();
        long id = readId(created);

        mockMvc.perform(post("/api/applications").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("schemeId", scheme1.getId()))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_APPLICATION"));

        mockMvc.perform(post("/api/applications/" + id + "/withdraw").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("reason", "Changed my mind for now."))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("WITHDRAWN"));

        mockMvc.perform(post("/api/applications").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("schemeId", scheme1.getId()))))
                .andExpect(status().isCreated());
    }

    @Test
    @DisplayName("A DEO enters drafts on behalf of a citizen and only the creator can edit them")
    void deoCreatesOnBehalfAndOwnershipIsEnforced() throws Exception {
        MockHttpSession creator = login(deo.getUsername());

        MvcResult created = mockMvc.perform(post("/api/applications").session(creator).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("schemeId", scheme1.getId(),
                                "beneficiaryId", beneficiary2.getId()))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.beneficiary.beneficiaryCode").value("BEN-2026-7002"))
                .andReturn();
        long id = readId(created);

        MockHttpSession otherDeo = login(deo2.getUsername());
        mockMvc.perform(put("/api/applications/" + id).session(otherDeo).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("schemeId", scheme2.getId()))))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/applications/" + id + "/submit").session(otherDeo).with(csrf()))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/applications").session(creator).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("schemeId", scheme2.getId()))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BENEFICIARY_REQUIRED"));

        mockMvc.perform(post("/api/applications/" + id + "/submit").session(creator).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUBMITTED"));

        MockHttpSession citizen = login(beneficiaryUser2.getUsername());
        mockMvc.perform(get("/api/applications/" + id).session(citizen))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.applicationNo").isNotEmpty());
    }

    @Test
    @DisplayName("Submission enforces the scheme window, beneficiary status and mandatory documents")
    void submissionGuardsAreEnforced() throws Exception {
        // Inactive beneficiary.
        Application inactiveDraft = createApplication("APP-2026-910001", beneficiary2, scheme1,
                ApplicationStatus.DRAFT, null, null);
        beneficiary2.setStatus(BeneficiaryStatus.INACTIVE);
        beneficiaryRepository.save(beneficiary2);
        MockHttpSession inactiveCitizen = login(beneficiaryUser2.getUsername());
        mockMvc.perform(post("/api/applications/" + inactiveDraft.getId() + "/submit")
                        .session(inactiveCitizen).with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BENEFICIARY_INACTIVE"));

        // Closed scheme window.
        Application windowDraft = createApplication("APP-2026-910002", beneficiary1, scheme2,
                ApplicationStatus.DRAFT, null, null);
        scheme2.setApplicationOpenTo(LocalDate.now().minusDays(1));
        schemeRepository.saveAndFlush(scheme2);
        MockHttpSession citizen = login(beneficiaryUser1.getUsername());
        mockMvc.perform(post("/api/applications/" + windowDraft.getId() + "/submit")
                        .session(citizen).with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SCHEME_NOT_ACCEPTING"));

        // Mandatory documents are not present yet.
        Application documentDraft = createApplication("APP-2026-910003", beneficiary1,
                documentScheme, ApplicationStatus.DRAFT, null, null);
        mockMvc.perform(post("/api/applications/" + documentDraft.getId() + "/submit")
                        .session(citizen).with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("MANDATORY_DOCUMENTS_MISSING"));

        // Ineligible advisory result blocks submission when the setting is on.
        Scheme eligibilityScheme = createScheme("SCH-2026-7010",
                "Flow Advisory Income Scheme", SchemeStatus.ACTIVE);
        eligibilityScheme.addEligibilityRule(new SchemeEligibilityRule(
                RuleField.ANNUAL_INCOME, RuleOperator.LTE, "100000", null,
                "Annual household income must not exceed INR 1,00,000.", 1));
        eligibilityScheme = schemeRepository.save(eligibilityScheme);
        Application eligibilityDraft = createApplication("APP-2026-910004", beneficiary1,
                eligibilityScheme, ApplicationStatus.DRAFT, null, null);
        mockMvc.perform(post("/api/applications/" + eligibilityDraft.getId() + "/submit")
                        .session(citizen).with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("APPLICATION_INELIGIBLE"));

        // The verdict that blocked submission is still recorded on the draft.
        mockMvc.perform(get("/api/applications/" + eligibilityDraft.getId()).session(citizen))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.eligibilityResult").value("INELIGIBLE"));

        // An inactive scheme cannot be chosen for a new draft.
        mockMvc.perform(post("/api/applications").session(citizen).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("schemeId", draftScheme.getId()))))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Verifier and officer claims enforce separation of duties and approval queues disbursement")
    void completeWorkflowAndSeparationOfDuties() throws Exception {
        long id = createAndSubmit(login(beneficiaryUser1.getUsername()), scheme1.getId());

        MockHttpSession verifierSession = login(verifier.getUsername());
        MockHttpSession verifierTwo = login(verifier2.getUsername());
        MockHttpSession officerSession = login(officer.getUsername());

        mockMvc.perform(post("/api/applications/" + id + "/verification")
                        .session(verifierSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("outcome", "COMPLETE"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATE_TRANSITION"));

        mockMvc.perform(post("/api/applications/" + id + "/claim-verification")
                        .session(verifierSession).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UNDER_VERIFICATION"))
                .andExpect(jsonPath("$.assignedVerifier.username").value("flow.verifier"));

        mockMvc.perform(post("/api/applications/" + id + "/claim-verification")
                        .session(verifierTwo).with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("APPLICATION_ALREADY_ASSIGNED"));

        mockMvc.perform(post("/api/applications/" + id + "/verification")
                        .session(verifierTwo).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("outcome", "COMPLETE"))))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/applications/" + id + "/decision")
                        .session(officerSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("decision", "APPROVE"))))
                .andExpect(status().isConflict());

        mockMvc.perform(post("/api/applications/" + id + "/verification")
                        .session(verifierSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("outcome", "COMPLETE",
                                "remarks", "Identity and details checked."))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("VERIFIED"))
                .andExpect(jsonPath("$.verifiedAt").isNotEmpty());

        mockMvc.perform(post("/api/applications/" + id + "/claim-review")
                        .session(officerSession).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UNDER_REVIEW"))
                .andExpect(jsonPath("$.assignedOfficer.username").value("flow.officer"));

        mockMvc.perform(post("/api/applications/" + id + "/decision")
                        .session(verifierSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("decision", "APPROVE"))))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/applications/" + id + "/decision")
                        .session(officerSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("decision", "APPROVE",
                                "remarks", "Meets the configured conditions."))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING_DISBURSEMENT"))
                .andExpect(jsonPath("$.decidedBy.username").value("flow.officer"))
                .andExpect(jsonPath("$.reviewedAt").isNotEmpty());

        var timeline = historyRepository.findTimeline(id);
        assertThat(timeline).extracting(entry -> entry.getAction()).contains(
                ApplicationAction.CREATED,
                ApplicationAction.SUBMITTED,
                ApplicationAction.CLAIMED_FOR_VERIFICATION,
                ApplicationAction.VERIFIED,
                ApplicationAction.CLAIMED_FOR_REVIEW,
                ApplicationAction.APPROVED,
                ApplicationAction.QUEUED_FOR_DISBURSEMENT);
        assertThat(notificationRepository.findAll()).anyMatch(notification ->
                notification.getType() == NotificationType.APPLICATION_APPROVED);
    }

    @Test
    @DisplayName("The correction cycle returns the claim to verification and ends in a recorded decision")
    void correctionCycleAndDecision() throws Exception {
        MockHttpSession citizen = login(beneficiaryUser1.getUsername());
        long id = createAndSubmit(citizen, scheme1.getId());
        MockHttpSession verifierSession = login(verifier.getUsername());
        MockHttpSession officerSession = login(officer.getUsername());

        claimVerification(id, verifierSession);
        mockMvc.perform(post("/api/applications/" + id + "/verification")
                        .session(verifierSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("outcome", "REQUEST_CORRECTION",
                                "remarks", "short"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("REMARKS_REQUIRED"));

        requestVerificationCorrection(id, verifierSession,
                "Please upload a clearer identity document.");

        mockMvc.perform(post("/api/applications/" + id + "/resubmit")
                        .session(citizen).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UNDER_VERIFICATION"))
                .andExpect(jsonPath("$.correctionCount").value(1));

        mockMvc.perform(post("/api/applications/" + id + "/verification")
                        .session(verifierSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("outcome", "COMPLETE",
                                "remarks", "Correction verified."))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("VERIFIED"));

        mockMvc.perform(post("/api/applications/" + id + "/claim-review")
                        .session(officerSession).with(csrf()))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/applications/" + id + "/decision")
                        .session(officerSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("decision", "REQUEST_CORRECTION",
                                "remarks", "Please clarify the household income."))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("NEEDS_CORRECTION"));

        mockMvc.perform(post("/api/applications/" + id + "/resubmit")
                        .session(citizen).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.correctionCount").value(2));
        mockMvc.perform(post("/api/applications/" + id + "/verification")
                        .session(verifierSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("outcome", "COMPLETE",
                                "remarks", "All documents correct."))))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/applications/" + id + "/claim-review")
                        .session(officerSession).with(csrf()))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/applications/" + id + "/decision")
                        .session(officerSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("decision", "REJECT", "remarks", "short"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("REMARKS_REQUIRED"));

        mockMvc.perform(post("/api/applications/" + id + "/decision")
                        .session(officerSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("decision", "REJECT",
                                "remarks", "The recorded income exceeds the configured limit."))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.decisionRemarks").value(
                        "The recorded income exceeds the configured limit."));

        var timeline = historyRepository.findTimeline(id);
        assertThat(timeline).extracting(entry -> entry.getAction()).containsSubsequence(
                ApplicationAction.CORRECTION_REQUESTED,
                ApplicationAction.CORRECTION_RESUBMITTED,
                ApplicationAction.CORRECTION_REQUESTED,
                ApplicationAction.CORRECTION_RESUBMITTED,
                ApplicationAction.REJECTED);

        // Rejection is terminal, so the citizen may apply to the same scheme again.
        mockMvc.perform(post("/api/applications").session(citizen).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("schemeId", scheme1.getId()))))
                .andExpect(status().isCreated());
    }

    @Test
    @DisplayName("Actions outside the transition table return 409 and terminal claims cannot be cancelled")
    void invalidTransitionsAreRejected() throws Exception {
        MockHttpSession citizen = login(beneficiaryUser1.getUsername());
        long id = createAndSubmit(citizen, scheme1.getId());

        mockMvc.perform(post("/api/applications/" + id + "/submit").session(citizen).with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATE_TRANSITION"));
        mockMvc.perform(post("/api/applications/" + id + "/withdraw").session(citizen).with(csrf()))
                .andExpect(status().isConflict());
        mockMvc.perform(put("/api/applications/" + id).session(citizen).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("schemeId", scheme2.getId()))))
                .andExpect(status().isConflict());

        MockHttpSession adminSession = login(admin.getUsername());
        mockMvc.perform(post("/api/applications/" + id + "/claim-review")
                        .session(login(officer.getUsername())).with(csrf()))
                .andExpect(status().isConflict());

        long withdrawn = createApplication("APP-2026-920001", beneficiary1, scheme2,
                ApplicationStatus.WITHDRAWN, null, null).getId();
        mockMvc.perform(post("/api/applications/" + withdrawn + "/cancel")
                        .session(adminSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("reason", "This claim is already withdrawn."))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATE_TRANSITION"));
    }

    @Test
    @DisplayName("Administrators assign staff and cancel claims with a mandatory reason")
    void administratorAssignsAndCancels() throws Exception {
        long id = createAndSubmit(login(beneficiaryUser1.getUsername()), scheme1.getId());
        MockHttpSession adminSession = login(admin.getUsername());

        mockMvc.perform(post("/api/applications/" + id + "/assign-verifier")
                        .session(adminSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("userId", deo.getId()))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_ASSIGNEE"));

        mockMvc.perform(post("/api/applications/" + id + "/assign-verifier")
                        .session(adminSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("userId", verifier2.getId()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UNDER_VERIFICATION"))
                .andExpect(jsonPath("$.assignedVerifier.username").value("flow.verifier2"));

        mockMvc.perform(post("/api/applications/" + id + "/claim-verification")
                        .session(login(verifier.getUsername())).with(csrf()))
                .andExpect(status().isConflict());

        mockMvc.perform(post("/api/applications/" + id + "/cancel")
                        .session(adminSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("reason", "short"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        mockMvc.perform(post("/api/applications/" + id + "/cancel")
                        .session(adminSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("reason",
                                "Cancelled after a duplicate claim was discovered."))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        assertThat(auditEventRepository.findAll()).anyMatch(event ->
                event.getAction() == AuditAction.VERIFIER_ASSIGNED);
        assertThat(auditEventRepository.findAll()).anyMatch(event ->
                event.getAction() == AuditAction.APPLICATION_CANCELLED);
    }

    @Test
    @DisplayName("Work queues are scoped by role and assignment")
    void workQueuesAreScoped() throws Exception {
        Application submittedUnassigned = createApplication("APP-2026-930001", beneficiary1,
                scheme1, ApplicationStatus.SUBMITTED, null, null);
        Application verificationAssigned = createApplication("APP-2026-930002", beneficiary2,
                scheme1, ApplicationStatus.UNDER_VERIFICATION, verifier, null);
        Application verifiedUnassigned = createApplication("APP-2026-930003", beneficiary1,
                scheme2, ApplicationStatus.VERIFIED, null, null);
        Application reviewAssigned = createApplication("APP-2026-930004", beneficiary2,
                scheme2, ApplicationStatus.UNDER_REVIEW, null, officer);
        Application approved = createApplication("APP-2026-930005", beneficiary1,
                scheme3, ApplicationStatus.APPROVED, null, null);
        createApplication("APP-2026-930006", beneficiary2, scheme3,
                ApplicationStatus.REJECTED, null, null);

        mockMvc.perform(get("/api/applications").session(login(verifier.getUsername())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[?(@.id == " + submittedUnassigned.getId() + ")]")
                        .exists())
                .andExpect(jsonPath("$.content[?(@.id == " + verificationAssigned.getId() + ")]")
                        .exists());

        mockMvc.perform(get("/api/applications").session(login(verifier2.getUsername())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(submittedUnassigned.getId()));

        mockMvc.perform(get("/api/applications").session(login(officer.getUsername())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[?(@.id == " + verifiedUnassigned.getId() + ")]")
                        .exists())
                .andExpect(jsonPath("$.content[?(@.id == " + reviewAssigned.getId() + ")]")
                        .exists());

        mockMvc.perform(get("/api/applications").session(login(
                        createUser("flow.disbursement", "Flow Disbursement",
                                RoleCode.DISBURSEMENT_OFFICER).getUsername())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(approved.getId()));

        mockMvc.perform(get("/api/applications").session(login(reports.getUsername())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(6));

        mockMvc.perform(get("/api/applications").session(login(deo.getUsername())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(6));

        mockMvc.perform(get("/api/applications").session(login(
                        beneficiaryUser1.getUsername())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3));

        mockMvc.perform(get("/api/applications").session(login(admin.getUsername())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(6));
    }

    /* ------------------------------------------------------------------ */
    /* Helpers                                                            */
    /* ------------------------------------------------------------------ */

    private long createAndSubmit(MockHttpSession session, Long schemeId) throws Exception {
        MvcResult created = mockMvc.perform(post("/api/applications").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("schemeId", schemeId))))
                .andExpect(status().isCreated())
                .andReturn();
        long id = readId(created);
        mockMvc.perform(post("/api/applications/" + id + "/submit").session(session).with(csrf()))
                .andExpect(status().isOk());
        return id;
    }

    private void claimVerification(long id, MockHttpSession session) throws Exception {
        mockMvc.perform(post("/api/applications/" + id + "/claim-verification")
                        .session(session).with(csrf()))
                .andExpect(status().isOk());
    }

    private void requestVerificationCorrection(long id, MockHttpSession session, String remarks)
            throws Exception {
        mockMvc.perform(post("/api/applications/" + id + "/verification")
                        .session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("outcome", "REQUEST_CORRECTION",
                                "remarks", remarks))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("NEEDS_CORRECTION"));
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
        Beneficiary beneficiary = new Beneficiary(code, fullName,
                LocalDate.of(1990, 1, 15));
        beneficiary.setUserAccount(account);
        beneficiary.setGender(Gender.FEMALE);
        beneficiary.setPhone("987650" + code.substring(code.length() - 4));
        beneficiary.setEmail(code.toLowerCase() + "@example.test");
        beneficiary.setAddressLine("12 Fictional Street");
        beneficiary.setDistrict("Madurai");
        beneficiary.setState("Tamil Nadu");
        beneficiary.setPincode("625001");
        beneficiary.setAnnualIncome(new BigDecimal("180000.00"));
        beneficiary.setCategory(BeneficiaryCategory.OBC);
        beneficiary.setOccupation("Tailor");
        beneficiary.setStatus(BeneficiaryStatus.ACTIVE);
        beneficiary.setCreatedBy(admin);
        return beneficiaryRepository.save(beneficiary);
    }

    private Scheme createScheme(String code, String name, SchemeStatus status) {
        Scheme scheme = new Scheme(code, name);
        scheme.setDescription("Fictional scheme used by workflow integration tests.");
        scheme.setEligibilityCriteria("Applicants must be fictional residents.");
        scheme.setBenefitDetails("A single fixed benefit.");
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

    private Application createApplication(String number, Beneficiary beneficiary, Scheme scheme,
                                          ApplicationStatus status, UserAccount verifierAccount,
                                          UserAccount officerAccount) {
        Application application = new Application(number, beneficiary, scheme);
        application.setStatus(status);
        application.setBeneficiarySnapshot("{\"fullName\":\"" + beneficiary.getFullName() + "\"}");
        application.setAssignedVerifier(verifierAccount);
        application.setAssignedOfficer(officerAccount);
        return applicationRepository.save(application);
    }

    private String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }
}