package com.gsbms.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.is;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import com.gsbms.domain.enums.EligibilityResult;
import com.gsbms.domain.enums.Gender;
import com.gsbms.domain.enums.RoleCode;
import com.gsbms.domain.enums.RuleField;
import com.gsbms.domain.enums.RuleOperator;
import com.gsbms.domain.enums.SchemeStatus;
import com.gsbms.domain.enums.SettingValueType;
import com.gsbms.entity.Application;
import com.gsbms.entity.Beneficiary;
import com.gsbms.entity.Role;
import com.gsbms.entity.Scheme;
import com.gsbms.entity.SchemeEligibilityRule;
import com.gsbms.entity.SystemSetting;
import com.gsbms.entity.UserAccount;
import com.gsbms.repository.ApplicationHistoryRepository;
import com.gsbms.repository.ApplicationRepository;
import com.gsbms.repository.AuditEventRepository;
import com.gsbms.repository.BeneficiaryRepository;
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
 * Phase 8 integration tests: typed rule evaluation, persisted explanations,
 * submission blocking, re-checks and the role/state guards around them.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:gsbms_phase8;MODE=MySQL;"
                + "DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class EligibilityManagementTest {

    private static final String PASSWORD = "Password@2026";
    private static final LocalDate TODAY = LocalDate.now(ZoneOffset.UTC);

    private final BCryptPasswordEncoder fixtureEncoder = new BCryptPasswordEncoder(4);
    private final AtomicInteger schemeSequence = new AtomicInteger(9000);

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
    private UserAccount officer;
    private UserAccount reports;
    private UserAccount beneficiaryUser1;
    private UserAccount beneficiaryUser2;
    private UserAccount beneficiaryUser3;
    private Beneficiary beneficiary1;

    @BeforeEach
    void setUp() {
        historyRepository.deleteAll();
        applicationRepository.deleteAll();
        beneficiaryRepository.deleteAll();
        schemeRepository.deleteAll();
        notificationRepository.deleteAll();
        auditEventRepository.deleteAll();
        userAccountRepository.deleteAll();
        roleRepository.deleteAll();
        systemSettingRepository.deleteAll();

        roles = new EnumMap<>(RoleCode.class);
        for (RoleCode code : RoleCode.values()) {
            roles.put(code, roleRepository.save(new Role(code, code.name(), code.name())));
        }

        admin = createUser("elig.admin", "Eligibility Admin", RoleCode.ADMINISTRATOR);
        deo = createUser("elig.deo", "Eligibility Data Entry", RoleCode.DATA_ENTRY_OPERATOR);
        deo2 = createUser("elig.deo2", "Eligibility Data Entry Two",
                RoleCode.DATA_ENTRY_OPERATOR);
        verifier = createUser("elig.verifier", "Eligibility Verifier", RoleCode.VERIFIER);
        officer = createUser("elig.officer", "Eligibility Officer", RoleCode.SCHEME_OFFICER);
        reports = createUser("elig.reports", "Eligibility Reports", RoleCode.REPORT_OFFICER);
        beneficiaryUser1 = createUser("elig.citizen1", "Eligibility Citizen One",
                RoleCode.BENEFICIARY);
        beneficiaryUser2 = createUser("elig.citizen2", "Eligibility Citizen Two",
                RoleCode.BENEFICIARY);
        beneficiaryUser3 = createUser("elig.citizen3", "Eligibility Citizen Three",
                RoleCode.BENEFICIARY);

        beneficiary1 = createBeneficiary("BEN-2026-9001", "Meera Eligible",
                beneficiaryUser1, TODAY.minusYears(35).minusDays(5), "210000.00",
                BeneficiaryCategory.SC, Gender.FEMALE, "Tamil Nadu", "Coimbatore", "Weaver");
        createBeneficiary("BEN-2026-9002", "Ravi Ineligible", beneficiaryUser2,
                TODAY.minusYears(68).minusDays(5), "900000.00", BeneficiaryCategory.GENERAL,
                Gender.MALE, "Karnataka", "Bengaluru", "Retired");
    }

    @Test
    @DisplayName("Creating a draft evaluates every active rule and stores an explanation")
    void draftCreationEvaluatesRules() throws Exception {
        Scheme scheme = createScheme(
                rule(RuleField.AGE, RuleOperator.BETWEEN, "18", "60",
                        "Applicant must be between 18 and 60 years old.", 1),
                rule(RuleField.ANNUAL_INCOME, RuleOperator.LTE, "250000", null,
                        "Income must not exceed INR 2,50,000.", 2),
                rule(RuleField.STATE, RuleOperator.IN, "Tamil Nadu,Kerala", null,
                        "Applicant must reside in Tamil Nadu or Kerala.", 3));
        MockHttpSession citizen = login(beneficiaryUser1.getUsername());

        long id = createDraft(citizen, scheme.getId());

        mockMvc.perform(get("/api/applications/" + id).session(citizen))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eligibilityResult").value("ELIGIBLE"))
                .andExpect(jsonPath("$.eligibilityCheckedAt").isNotEmpty())
                .andExpect(jsonPath("$.eligibilityDetails.result").value("ELIGIBLE"))
                .andExpect(jsonPath("$.eligibilityDetails.rulesEvaluated").value(3))
                .andExpect(jsonPath("$.eligibilityDetails.rulesFailed").value(0))
                .andExpect(jsonPath("$.eligibilityDetails.rules.length()").value(3))
                .andExpect(jsonPath("$.eligibilityDetails.rules[*].passed")
                        .value(everyItem(is(true))))
                .andExpect(jsonPath("$.eligibilityDetails.rules[0].fieldLabel").value("Age"))
                .andExpect(jsonPath("$.eligibilityDetails.rules[0].actual").value("35 years"))
                .andExpect(jsonPath("$.eligibilityDetails.rules[2].expected")
                        .value("Tamil Nadu, Kerala"))
                .andExpect(jsonPath("$.eligibilityDetails.summary",
                        containsString("meet all 3 configured conditions")))
                .andExpect(jsonPath("$.eligibilityDetails.advisoryNotice",
                        containsString("advisory only")))
                .andExpect(jsonPath("$.history[?(@.action == 'ELIGIBILITY_CHECKED')]").exists());

        assertThat(historyRepository.findTimeline(id))
                .anyMatch(entry -> entry.getAction() == ApplicationAction.ELIGIBILITY_CHECKED);
        assertThat(auditEventRepository.findAll())
                .anyMatch(event -> event.getAction() == AuditAction.ELIGIBILITY_CHECKED);
    }

    @Test
    @DisplayName("An ineligible draft explains each failed condition with the recorded value")
    void ineligibleDraftExplainsFailures() throws Exception {
        Scheme scheme = createScheme(
                rule(RuleField.AGE, RuleOperator.BETWEEN, "18", "60",
                        "Applicant must be between 18 and 60 years old.", 1),
                rule(RuleField.ANNUAL_INCOME, RuleOperator.LTE, "250000", null,
                        "Income must not exceed INR 2,50,000.", 2));
        MockHttpSession other = login(beneficiaryUser2.getUsername());

        long id = createDraft(other, scheme.getId());

        mockMvc.perform(get("/api/applications/" + id).session(other))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eligibilityResult").value("INELIGIBLE"))
                .andExpect(jsonPath("$.eligibilityDetails.rulesFailed").value(2))
                .andExpect(jsonPath("$.eligibilityDetails.rules[?(@.field == 'AGE')].passed")
                        .value(false))
                .andExpect(jsonPath("$.eligibilityDetails.rules[?(@.field == 'AGE')].actual")
                        .value("68 years"))
                .andExpect(jsonPath(
                        "$.eligibilityDetails.rules[?(@.field == 'ANNUAL_INCOME')].actual")
                        .value("900000.00"))
                .andExpect(jsonPath(
                        "$.eligibilityDetails.rules[?(@.field == 'ANNUAL_INCOME')]"
                                + ".failureMessage")
                        .value("Income must not exceed INR 2,50,000."))
                .andExpect(jsonPath("$.eligibilityDetails.summary",
                        containsString("2 of 2 configured conditions")));
    }

    @Test
    @DisplayName("An ineligible draft cannot be submitted while blocking is enabled")
    void submissionIsBlockedForIneligibleDraft() throws Exception {
        Scheme scheme = createScheme(
                rule(RuleField.ANNUAL_INCOME, RuleOperator.LTE, "250000", null,
                        "Income must not exceed INR 2,50,000.", 1));
        MockHttpSession other = login(beneficiaryUser2.getUsername());
        long id = createDraft(other, scheme.getId());

        mockMvc.perform(post("/api/applications/" + id + "/submit").session(other).with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("APPLICATION_INELIGIBLE"))
                .andExpect(jsonPath("$.message", containsString("Income must not exceed")));

        // The advisory result that caused the block is still recorded.
        mockMvc.perform(get("/api/applications/" + id).session(other))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.eligibilityResult").value("INELIGIBLE"))
                .andExpect(jsonPath("$.history[?(@.action == 'ELIGIBILITY_CHECKED')]").exists());
    }

    @Test
    @DisplayName("Blocking can be disabled by an administrator setting without hiding the verdict")
    void blockingSettingIsHonoured() throws Exception {
        systemSettingRepository.save(new SystemSetting(
                "applications.eligibility-blocking-enabled", "false",
                SettingValueType.BOOLEAN, "Whether an advisory INELIGIBLE result blocks."));
        Scheme scheme = createScheme(
                rule(RuleField.ANNUAL_INCOME, RuleOperator.LTE, "250000", null,
                        "Income must not exceed INR 2,50,000.", 1));
        MockHttpSession other = login(beneficiaryUser2.getUsername());
        long id = createDraft(other, scheme.getId());

        mockMvc.perform(post("/api/applications/" + id + "/submit").session(other).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.eligibilityResult").value("INELIGIBLE"));
    }

    @Test
    @DisplayName("Re-checking refreshes the verdict after the beneficiary record changes")
    void recheckRefreshesTheStoredVerdict() throws Exception {
        Scheme scheme = createScheme(
                rule(RuleField.ANNUAL_INCOME, RuleOperator.LTE, "250000", null,
                        "Income must not exceed INR 2,50,000.", 1));
        MockHttpSession citizen = login(beneficiaryUser1.getUsername());
        long id = createDraft(citizen, scheme.getId());

        beneficiary1.setAnnualIncome(new BigDecimal("640000.00"));
        beneficiaryRepository.saveAndFlush(beneficiary1);

        mockMvc.perform(post("/api/applications/" + id + "/eligibility-check")
                        .session(citizen).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eligibilityResult").value("INELIGIBLE"))
                .andExpect(jsonPath(
                        "$.eligibilityDetails.rules[?(@.field == 'ANNUAL_INCOME')].actual")
                        .value("640000.00"));

        mockMvc.perform(post("/api/applications/" + id + "/submit")
                        .session(citizen).with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("APPLICATION_INELIGIBLE"));

        assertThat(historyRepository.findTimeline(id).stream()
                .filter(entry -> entry.getAction() == ApplicationAction.ELIGIBILITY_CHECKED)
                .count()).isEqualTo(3);
    }

    @Test
    @DisplayName("Inactive rules are ignored and a scheme without rules is advisory eligible")
    void inactiveRulesAndEmptyRuleSets() throws Exception {
        Scheme mixed = createScheme(
                rule(RuleField.ANNUAL_INCOME, RuleOperator.LTE, "250000", null,
                        "Income must not exceed INR 2,50,000.", 1),
                inactiveRule(RuleField.GENDER, RuleOperator.EQ, "MALE", null,
                        "This scheme is limited to male applicants.", 2));
        Scheme empty = createScheme();
        MockHttpSession citizen = login(beneficiaryUser1.getUsername());

        JsonNode mixedDetail = detail(createDraft(citizen, mixed.getId()), citizen);
        assertThat(mixedDetail.at("/eligibilityResult").asText()).isEqualTo("ELIGIBLE");
        assertThat(mixedDetail.at("/eligibilityDetails/rulesEvaluated").asInt()).isEqualTo(1);
        assertThat(mixedDetail.at("/eligibilityDetails/rules").size()).isEqualTo(1);

        JsonNode emptyDetail = detail(createDraft(citizen, empty.getId()), citizen);
        assertThat(emptyDetail.at("/eligibilityResult").asText()).isEqualTo("ELIGIBLE");
        assertThat(emptyDetail.at("/eligibilityDetails/rulesEvaluated").asInt()).isZero();
        assertThat(emptyDetail.at("/eligibilityDetails/summary").asText())
                .contains("No eligibility conditions");
    }

    @Test
    @DisplayName("Every supported field and operator is evaluated with typed comparisons")
    void operatorAndFieldCoverage() throws Exception {
        assertEligibility(rule(RuleField.AGE, RuleOperator.GTE, "18", null, "Age too low.", 1),
                beneficiary1, "ELIGIBLE", "35 years");
        assertEligibility(rule(RuleField.AGE, RuleOperator.LT, "60", null, "Age too high.", 1),
                beneficiary1, "ELIGIBLE", "35 years");
        assertEligibility(rule(RuleField.AGE, RuleOperator.GTE, "60", null, "Age too low.", 1),
                beneficiary1, "INELIGIBLE", "35 years");
        assertEligibility(rule(RuleField.ANNUAL_INCOME, RuleOperator.BETWEEN, "200000", "220000",
                "Income outside the band.", 1), beneficiary1, "ELIGIBLE", "210000.00");
        assertEligibility(rule(RuleField.ANNUAL_INCOME, RuleOperator.GT, "250000", null,
                "Income too low.", 1), beneficiary1, "INELIGIBLE", "210000.00");
        assertEligibility(rule(RuleField.GENDER, RuleOperator.EQ, "female", null,
                "Limited to female applicants.", 1), beneficiary1, "ELIGIBLE", "FEMALE");
        assertEligibility(rule(RuleField.CATEGORY, RuleOperator.IN, "ST,SC", null,
                "Category not covered.", 1), beneficiary1, "ELIGIBLE", "SC");
        assertEligibility(rule(RuleField.DISTRICT, RuleOperator.EQ, "Coimbatore", null,
                "District not covered.", 1), beneficiary1, "ELIGIBLE", "Coimbatore");
        assertEligibility(rule(RuleField.STATE, RuleOperator.NEQ, "Kerala", null,
                "State not covered.", 1), beneficiary1, "ELIGIBLE", "Tamil Nadu");
        assertEligibility(rule(RuleField.OCCUPATION, RuleOperator.IN, "Weaver,Tailor", null,
                "Occupation not covered.", 1), beneficiary1, "ELIGIBLE", "Weaver");
        assertEligibility(rule(RuleField.OCCUPATION, RuleOperator.IN, "Driver", null,
                "Occupation not covered.", 1), beneficiary1, "INELIGIBLE", "Weaver");

        Beneficiary noOccupation = createBeneficiary("BEN-2026-9003", "Asha Not Recorded",
                beneficiaryUser3, TODAY.minusYears(30), "150000.00", BeneficiaryCategory.OBC,
                Gender.FEMALE, "Kerala", "Kochi", null);
        assertEligibility(rule(RuleField.OCCUPATION, RuleOperator.IN, "Weaver", null,
                "Occupation not covered.", 1), noOccupation, "INELIGIBLE", "Not recorded");
    }

    @Test
    @DisplayName("Re-check permissions and lifecycle state are enforced")
    void checkPermissionsAndState() throws Exception {
        Scheme scheme = createScheme(
                rule(RuleField.ANNUAL_INCOME, RuleOperator.LTE, "250000", null,
                        "Income must not exceed INR 2,50,000.", 1));
        MockHttpSession citizen = login(beneficiaryUser1.getUsername());
        long id = createDraft(citizen, scheme.getId());

        mockMvc.perform(post("/api/applications/" + id + "/eligibility-check")
                        .session(login(beneficiaryUser2.getUsername())).with(csrf()))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/applications/" + id + "/eligibility-check")
                        .session(login(reports.getUsername())).with(csrf()))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/applications/" + id + "/eligibility-check")
                        .session(login(deo2.getUsername())).with(csrf()))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/applications/" + id + "/eligibility-check")
                        .session(login(admin.getUsername())).with(csrf()))
                .andExpect(status().isOk());

        // A verifier can re-check an unclaimed submitted application.
        MockHttpSession verifierSession = login(verifier.getUsername());
        mockMvc.perform(post("/api/applications/" + id + "/submit").session(citizen).with(csrf()))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/applications/" + id + "/eligibility-check")
                        .session(verifierSession).with(csrf()))
                .andExpect(status().isOk());

        // Once a decision has been recorded the advisory check is closed.
        Application application = applicationRepository.findById(id).orElseThrow();
        application.setStatus(ApplicationStatus.APPROVED);
        applicationRepository.saveAndFlush(application);
        mockMvc.perform(post("/api/applications/" + id + "/eligibility-check")
                        .session(login(admin.getUsername())).with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ELIGIBILITY_CHECK_CLOSED"));
    }

    @Test
    @DisplayName("A data entry operator who created the draft can re-check it")
    void creatingDeoCanRecheck() throws Exception {
        Scheme scheme = createScheme(
                rule(RuleField.ANNUAL_INCOME, RuleOperator.LTE, "250000", null,
                        "Income must not exceed INR 2,50,000.", 1));
        MockHttpSession creator = login(deo.getUsername());
        MvcResult created = mockMvc.perform(post("/api/applications").session(creator).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("schemeId", scheme.getId(),
                                "beneficiaryId", beneficiary1.getId()))))
                .andExpect(status().isCreated())
                .andReturn();
        long id = readId(created);

        mockMvc.perform(post("/api/applications/" + id + "/eligibility-check")
                        .session(creator).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.history[?(@.actorRole == 'DATA_ENTRY_OPERATOR')]")
                        .exists());
    }

    /* ------------------------------------------------------------------ */
    /* Helpers                                                            */
    /* ------------------------------------------------------------------ */

    private void assertEligibility(SchemeEligibilityRule rule, Beneficiary beneficiary,
                                   String expectedResult, String expectedActual)
            throws Exception {
        Scheme scheme = createScheme(rule);
        JsonNode detail = detail(createDraft(login(
                beneficiary.getUserAccount().getUsername()), scheme.getId()),
                login(beneficiary.getUserAccount().getUsername()));
        assertThat(detail.at("/eligibilityResult").asText())
                .as("result for " + rule.getFieldCode() + " " + rule.getOperator())
                .isEqualTo(expectedResult);
        assertThat(detail.at("/eligibilityDetails/rules/0/actual").asText())
                .isEqualTo(expectedActual);
    }

    private JsonNode detail(long id, MockHttpSession session) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/applications/" + id).session(session))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private long createDraft(MockHttpSession session, Long schemeId) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/applications").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("schemeId", schemeId))))
                .andExpect(status().isCreated())
                .andReturn();
        return readId(result);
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

    private Beneficiary createBeneficiary(String code, String fullName, UserAccount account,
                                          LocalDate dateOfBirth, String annualIncome,
                                          BeneficiaryCategory category, Gender gender,
                                          String state, String district, String occupation) {
        Beneficiary beneficiary = new Beneficiary(code, fullName, dateOfBirth);
        beneficiary.setUserAccount(account);
        beneficiary.setGender(gender);
        beneficiary.setPhone("987650" + code.substring(code.length() - 4));
        beneficiary.setEmail(code.toLowerCase() + "@example.test");
        beneficiary.setAddressLine("44 Fictional Avenue");
        beneficiary.setDistrict(district);
        beneficiary.setState(state);
        beneficiary.setPincode("641001");
        beneficiary.setAnnualIncome(new BigDecimal(annualIncome));
        beneficiary.setCategory(category);
        beneficiary.setOccupation(occupation);
        beneficiary.setStatus(BeneficiaryStatus.ACTIVE);
        beneficiary.setCreatedBy(admin);
        return beneficiaryRepository.save(beneficiary);
    }

    private Scheme createScheme(SchemeEligibilityRule... rules) {
        int sequence = schemeSequence.incrementAndGet();
        Scheme scheme = new Scheme("SCH-2026-" + sequence, "Advisory Scheme " + sequence);
        scheme.setDescription("Fictional scheme used by eligibility integration tests.");
        scheme.setEligibilityCriteria("Configured conditions are advisory.");
        scheme.setBenefitDetails("A single fixed benefit.");
        scheme.setBenefitType(BenefitType.CASH);
        scheme.setDefaultBenefitAmount(new BigDecimal("7500.00"));
        scheme.setAllowsInstallments(false);
        scheme.setMaxInstallments(1);
        scheme.setApplicationOpenFrom(TODAY.minusDays(10));
        scheme.setApplicationOpenTo(TODAY.plusDays(10));
        scheme.setStatus(SchemeStatus.ACTIVE);
        scheme.setCreatedBy(admin);
        for (SchemeEligibilityRule rule : rules) {
            scheme.addEligibilityRule(rule);
        }
        return schemeRepository.save(scheme);
    }

    private static SchemeEligibilityRule rule(RuleField field, RuleOperator operator,
                                              String value1, String value2,
                                              String failureMessage, int order) {
        return new SchemeEligibilityRule(field, operator, value1, value2,
                failureMessage, order);
    }

    private static SchemeEligibilityRule inactiveRule(RuleField field, RuleOperator operator,
                                                      String value1, String value2,
                                                      String failureMessage, int order) {
        SchemeEligibilityRule rule = rule(field, operator, value1, value2,
                failureMessage, order);
        rule.setActive(false);
        return rule;
    }

    private String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }
}
