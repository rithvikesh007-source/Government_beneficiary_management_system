package com.gsbms.config;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gsbms.domain.enums.ApplicationAction;
import com.gsbms.domain.enums.ApplicationStatus;
import com.gsbms.domain.enums.AuditAction;
import com.gsbms.domain.enums.BeneficiaryCategory;
import com.gsbms.domain.enums.BenefitType;
import com.gsbms.domain.enums.DocumentStatus;
import com.gsbms.domain.enums.DocumentTypeCode;
import com.gsbms.domain.enums.EligibilityResult;
import com.gsbms.domain.enums.Gender;
import com.gsbms.domain.enums.NotificationType;
import com.gsbms.domain.enums.PaymentStatus;
import com.gsbms.domain.enums.RoleCode;
import com.gsbms.domain.enums.RuleField;
import com.gsbms.domain.enums.RuleOperator;
import com.gsbms.domain.enums.SchemeStatus;
import com.gsbms.domain.enums.SettingValueType;
import com.gsbms.entity.Application;
import com.gsbms.entity.ApplicationHistory;
import com.gsbms.entity.AuditEvent;
import com.gsbms.entity.Beneficiary;
import com.gsbms.entity.Benefit;
import com.gsbms.entity.Document;
import com.gsbms.entity.Notification;
import com.gsbms.entity.Role;
import com.gsbms.entity.Scheme;
import com.gsbms.entity.SchemeEligibilityRule;
import com.gsbms.entity.SchemeRequiredDocument;
import com.gsbms.entity.SystemSetting;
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
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.EnumMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Loads the fictional demonstration data set described in the project plan.
 *
 * <p>Activated only when {@code app.seed-demo-data=true} (the default for the
 * {@code dev} profile). The seeder is idempotent at the level that matters for
 * a development database: if any user account already exists it leaves the
 * database untouched. It refuses to invent half a data set.</p>
 *
 * <p>Every person, scheme and payment reference here is fictional. Scheme names
 * deliberately do not reproduce real government programme names.</p>
 */
@Component
@ConditionalOnProperty(name = "app.seed-demo-data", havingValue = "true")
public class DemoDataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);

    /** 1×1 transparent PNG used as a stand-in for scanned documents. */
    private static final byte[] PLACEHOLDER_PNG = Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==");

    private final RoleRepository roleRepository;
    private final UserAccountRepository userAccountRepository;
    private final BeneficiaryRepository beneficiaryRepository;
    private final SchemeRepository schemeRepository;
    private final ApplicationRepository applicationRepository;
    private final ApplicationHistoryRepository historyRepository;
    private final DocumentRepository documentRepository;
    private final BenefitRepository benefitRepository;
    private final NotificationRepository notificationRepository;
    private final AuditEventRepository auditEventRepository;
    private final SystemSettingRepository systemSettingRepository;
    private final PasswordEncoder passwordEncoder;
    private final ObjectMapper objectMapper;
    private final Path uploadRoot;

    public DemoDataSeeder(RoleRepository roleRepository,
                          UserAccountRepository userAccountRepository,
                          BeneficiaryRepository beneficiaryRepository,
                          SchemeRepository schemeRepository,
                          ApplicationRepository applicationRepository,
                          ApplicationHistoryRepository historyRepository,
                          DocumentRepository documentRepository,
                          BenefitRepository benefitRepository,
                          NotificationRepository notificationRepository,
                          AuditEventRepository auditEventRepository,
                          SystemSettingRepository systemSettingRepository,
                          PasswordEncoder passwordEncoder,
                          ObjectMapper objectMapper,
                          @Value("${app.upload-dir}") String uploadDir) {
        this.roleRepository = roleRepository;
        this.userAccountRepository = userAccountRepository;
        this.beneficiaryRepository = beneficiaryRepository;
        this.schemeRepository = schemeRepository;
        this.applicationRepository = applicationRepository;
        this.historyRepository = historyRepository;
        this.documentRepository = documentRepository;
        this.benefitRepository = benefitRepository;
        this.notificationRepository = notificationRepository;
        this.auditEventRepository = auditEventRepository;
        this.systemSettingRepository = systemSettingRepository;
        this.passwordEncoder = passwordEncoder;
        this.objectMapper = objectMapper;
        this.uploadRoot = Path.of(uploadDir).toAbsolutePath().normalize();
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        Map<RoleCode, Role> roles = ensureRoles();
        ensureSettings();
        long existingUsers = userAccountRepository.count();
        if (existingUsers > 0) {
            log.info("Demo seed skipped: {} user account(s) already present.", existingUsers);
            return;
        }

        log.info("Seeding fictional GSBMS demo data...");

        UserAccount admin = createUser(roles, "admin", "Admin@2026", "Aarav Menon",
                "admin@gsbms.local", "9000000001", RoleCode.ADMINISTRATOR);
        UserAccount officer = createUser(roles, "officer", "Officer@2026", "Priya Raghavan",
                "officer@gsbms.local", "9000000002", RoleCode.SCHEME_OFFICER);
        UserAccount verifier = createUser(roles, "verifier", "Verifier@2026", "Karthik Subramanian",
                "verifier@gsbms.local", "9000000003", RoleCode.VERIFIER);
        UserAccount disbursement = createUser(roles, "disbursement", "Disburse@2026", "Meera Iyer",
                "disbursement@gsbms.local", "9000000004", RoleCode.DISBURSEMENT_OFFICER);
        UserAccount reportOfficer = createUser(roles, "reports", "Reports@2026", "Rahul Nair",
                "reports@gsbms.local", "9000000005", RoleCode.REPORT_OFFICER);
        UserAccount deo = createUser(roles, "deo", "Deo@2026", "Sneha Pillai",
                "deo@gsbms.local", "9000000006", RoleCode.DATA_ENTRY_OPERATOR);
        UserAccount beneficiaryOneUser = createUser(roles, "beneficiary1", "Beneficiary@2026",
                "Ananya Krishnan", "ananya.krishnan@example.test", "9000000007", RoleCode.BENEFICIARY);
        UserAccount beneficiaryTwoUser = createUser(roles, "beneficiary2", "Beneficiary@2026",
                "Vikram Desai", "vikram.desai@example.test", "9000000008", RoleCode.BENEFICIARY);

        Beneficiary ananya = createBeneficiary("BEN-2026-0001", "Ananya Krishnan",
                LocalDate.of(1994, 3, 12), Gender.FEMALE, "9000000007",
                "ananya.krishnan@example.test", "12 Rose Lane, Harbour Colony", "Chennai",
                "Tamil Nadu", "600001", "180000.00", BeneficiaryCategory.OBC, "Tailor",
                beneficiaryOneUser, deo, 210);
        Beneficiary vikram = createBeneficiary("BEN-2026-0002", "Vikram Desai",
                LocalDate.of(1988, 7, 5), Gender.MALE, "9000000008",
                "vikram.desai@example.test", "48 Market Street, Old Town", "Coimbatore",
                "Tamil Nadu", "641001", "240000.00", BeneficiaryCategory.GENERAL, "Driver",
                beneficiaryTwoUser, deo, 200);
        Beneficiary lakshmi = createBeneficiary("BEN-2026-0003", "Lakshmi Narayanan",
                LocalDate.of(1962, 1, 20), Gender.FEMALE, "9000000011", null,
                "7 Temple Road, North Quarter", "Madurai", "Tamil Nadu", "625001",
                "95000.00", BeneficiaryCategory.SC, "Retired teacher", null, deo, 190);
        Beneficiary arjun = createBeneficiary("BEN-2026-0004", "Arjun Reddy",
                LocalDate.of(2006, 9, 14), Gender.MALE, "9000000012", null,
                "23 College Lane, Sector 4", "Hyderabad", "Telangana", "500001",
                "150000.00", BeneficiaryCategory.OBC, "Student", null, deo, 180);
        Beneficiary fatima = createBeneficiary("BEN-2026-0005", "Fatima Sheikh",
                LocalDate.of(1999, 11, 30), Gender.FEMALE, "9000000013", null,
                "9 Bazaar Road, Beach Ward", "Kozhikode", "Kerala", "673001",
                "210000.00", BeneficiaryCategory.EWS, "Shopkeeper", null, deo, 175);
        Beneficiary rohan = createBeneficiary("BEN-2026-0006", "Rohan Patil",
                LocalDate.of(1979, 4, 18), Gender.MALE, "9000000014", null,
                "5 Workshop Lane, Industrial Area", "Pune", "Maharashtra", "411001",
                "320000.00", BeneficiaryCategory.GENERAL, "Mechanic", null, deo, 170);
        Beneficiary divya = createBeneficiary("BEN-2026-0007", "Divya Menon",
                LocalDate.of(2003, 6, 22), Gender.FEMALE, "9000000015", null,
                "31 Backwater Street, Ward 8", "Kochi", "Kerala", "682001",
                "130000.00", BeneficiaryCategory.SC, "Student", null, deo, 160);
        Beneficiary suresh = createBeneficiary("BEN-2026-0008", "Suresh Kumar",
                LocalDate.of(1955, 12, 2), Gender.MALE, "9000000016", null,
                "2 Garden Extension, South Quarter", "Chennai", "Tamil Nadu", "600002",
                "110000.00", BeneficiaryCategory.OBC, "Retired clerk", null, deo, 150);
        Beneficiary priyanka = createBeneficiary("BEN-2026-0009", "Priyanka Joshi",
                LocalDate.of(1990, 2, 8), Gender.FEMALE, "9000000017", null,
                "17 Lake View Road, Block C", "Bengaluru", "Karnataka", "560001",
                "480000.00", BeneficiaryCategory.GENERAL, "Consultant", null, deo, 140);
        Beneficiary irfan = createBeneficiary("BEN-2026-0010", "Mohammed Irfan",
                LocalDate.of(1985, 8, 25), Gender.MALE, "9000000018", null,
                "64 Harbour Road, Fish Market", "Chennai", "Tamil Nadu", "600003",
                "200000.00", BeneficiaryCategory.OBC, "Street vendor", null, deo, 130);

        Scheme sunrise = createScheme("SCH-2026-001", "Sunrise Rural Livelihood Grant",
                BenefitType.CASH, "25000.00", 2,
                LocalDate.now().minusMonths(4), LocalDate.now().plusMonths(9), admin);
        sunrise.setDescription("A fictional livelihood support grant used in this academic prototype "
                + "to demonstrate a cash scheme paid in instalments.");
        sunrise.setEligibilityCriteria("Applicants must be adults of working age, resident in one "
                + "of the configured states, with an annual household income at or below the "
                + "configured limit. The automated check is advisory; a verifier confirms the "
                + "documents before any decision.");
        sunrise.setBenefitDetails("A total grant of INR 25,000 paid as two equal instalments after "
                + "approval.");
        addRule(sunrise, RuleField.AGE, RuleOperator.BETWEEN, "18", "60",
                "Applicant must be between 18 and 60 years old.", 1);
        addRule(sunrise, RuleField.ANNUAL_INCOME, RuleOperator.LTE, "250000", null,
                "Annual household income must not exceed INR 2,50,000.", 2);
        addRule(sunrise, RuleField.STATE, RuleOperator.IN, "Tamil Nadu,Kerala", null,
                "Applicant must reside in Tamil Nadu or Kerala.", 3);
        addDocumentRequirement(sunrise, DocumentTypeCode.IDENTITY_PROOF, "Government photo identity", true, 1);
        addDocumentRequirement(sunrise, DocumentTypeCode.INCOME_CERTIFICATE, "Household income certificate", true, 2);
        addDocumentRequirement(sunrise, DocumentTypeCode.BANK_PASSBOOK, "Bank passbook first page", true, 3);
        schemeRepository.save(sunrise);

        Scheme greenValley = createScheme("SCH-2026-002", "Green Valley Student Scholarship",
                BenefitType.SCHOLARSHIP, "18000.00", 2,
                LocalDate.now().minusMonths(2), LocalDate.now().plusMonths(6), admin);
        greenValley.setDescription("An invented scholarship for students from lower-income "
                + "households continuing secondary or higher education.");
        greenValley.setEligibilityCriteria("Applicants must be students within the configured age "
                + "band, belong to one of the listed social categories, and have an annual household "
                + "income within the configured limit. Final selection remains a manual decision.");
        greenValley.setBenefitDetails("INR 18,000 per academic year, paid in two instalments of "
                + "INR 9,000.");
        addRule(greenValley, RuleField.AGE, RuleOperator.BETWEEN, "16", "25",
                "Applicant must be between 16 and 25 years old.", 1);
        addRule(greenValley, RuleField.ANNUAL_INCOME, RuleOperator.LTE, "400000", null,
                "Annual household income must not exceed INR 4,00,000.", 2);
        addRule(greenValley, RuleField.CATEGORY, RuleOperator.IN, "SC,ST,OBC,EWS", null,
                "Scholarship is limited to the configured social categories.", 3);
        addDocumentRequirement(greenValley, DocumentTypeCode.IDENTITY_PROOF, "Government photo identity", true, 1);
        addDocumentRequirement(greenValley, DocumentTypeCode.INCOME_CERTIFICATE, "Household income certificate", true, 2);
        addDocumentRequirement(greenValley, DocumentTypeCode.STUDENT_PROOF, "Current student enrolment proof", true, 3);
        addDocumentRequirement(greenValley, DocumentTypeCode.BANK_PASSBOOK, "Bank passbook first page", true, 4);
        schemeRepository.save(greenValley);

        Scheme harbour = createScheme("SCH-2026-003", "Harbour Skills Equipment Support",
                BenefitType.KIT, "12000.00", 1,
                LocalDate.now().minusMonths(5), LocalDate.now().plusMonths(4), admin);
        harbour.setDescription("An invented equipment kit scheme for people entering skilled "
                + "trades, used to demonstrate non-cash benefits.");
        harbour.setEligibilityCriteria("Applicants must be adults below the configured age, with "
                + "an annual household income within the configured limit.");
        harbour.setBenefitDetails("One tool kit valued at INR 12,000, recorded as a kit benefit.");
        addRule(harbour, RuleField.AGE, RuleOperator.BETWEEN, "18", "45",
                "Applicant must be between 18 and 45 years old.", 1);
        addRule(harbour, RuleField.ANNUAL_INCOME, RuleOperator.LTE, "300000", null,
                "Annual household income must not exceed INR 3,00,000.", 2);
        addDocumentRequirement(harbour, DocumentTypeCode.IDENTITY_PROOF, "Government photo identity", true, 1);
        addDocumentRequirement(harbour, DocumentTypeCode.INCOME_CERTIFICATE, "Household income certificate", true, 2);
        addDocumentRequirement(harbour, DocumentTypeCode.RESIDENCE_PROOF, "Proof of residence", true, 3);
        schemeRepository.save(harbour);

        Scheme neelgiri = createScheme("SCH-2026-004", "Neelgiri Senior Citizen Care Allowance",
                BenefitType.CASH, "9000.00", 1,
                LocalDate.now().minusMonths(6), LocalDate.now().plusMonths(6), admin);
        neelgiri.setDescription("An invented care allowance for senior citizens, modelled as a "
                + "single annual cash benefit in this prototype.");
        neelgiri.setEligibilityCriteria("Applicants must be at least 60 years old and have an "
                + "annual household income within the configured limit.");
        neelgiri.setBenefitDetails("INR 9,000 per year, disbursed as a single instalment.");
        addRule(neelgiri, RuleField.AGE, RuleOperator.GTE, "60", null,
                "Applicant must be at least 60 years old.", 1);
        addRule(neelgiri, RuleField.ANNUAL_INCOME, RuleOperator.LTE, "200000", null,
                "Annual household income must not exceed INR 2,00,000.", 2);
        addDocumentRequirement(neelgiri, DocumentTypeCode.IDENTITY_PROOF, "Government photo identity", true, 1);
        addDocumentRequirement(neelgiri, DocumentTypeCode.INCOME_CERTIFICATE, "Household income certificate", true, 2);
        addDocumentRequirement(neelgiri, DocumentTypeCode.PHOTO, "Recent passport photograph", false, 3);
        schemeRepository.save(neelgiri);

        Scheme sakura = createScheme("SCH-2026-005", "Sakura Women Entrepreneurship Fund",
                BenefitType.CASH, "40000.00", 1,
                LocalDate.now().minusMonths(3), LocalDate.now().plusMonths(6), admin);
        sakura.setDescription("An invented seed-funding scheme for women starting small "
                + "enterprises.");
        sakura.setEligibilityCriteria("Applicants must identify as female, be within the "
                + "configured age band, and have an annual household income within the configured "
                + "limit.");
        sakura.setBenefitDetails("INR 40,000 seed capital, disbursed as a single instalment.");
        addRule(sakura, RuleField.GENDER, RuleOperator.EQ, "FEMALE", null,
                "This scheme is limited to female applicants.", 1);
        addRule(sakura, RuleField.AGE, RuleOperator.BETWEEN, "21", "55",
                "Applicant must be between 21 and 55 years old.", 2);
        addRule(sakura, RuleField.ANNUAL_INCOME, RuleOperator.LTE, "500000", null,
                "Annual household income must not exceed INR 5,00,000.", 3);
        addDocumentRequirement(sakura, DocumentTypeCode.IDENTITY_PROOF, "Government photo identity", true, 1);
        addDocumentRequirement(sakura, DocumentTypeCode.BANK_PASSBOOK, "Bank passbook first page", true, 2);
        addDocumentRequirement(sakura, DocumentTypeCode.RESIDENCE_PROOF, "Proof of residence", true, 3);
        schemeRepository.save(sakura);

        Scheme coastal = createScheme("SCH-2026-006", "Coastal Fisherfolk Housing Assistance",
                BenefitType.SERVICE, "60000.00", 1,
                LocalDate.now().minusYears(2), LocalDate.now().minusMonths(8), admin);
        coastal.setDescription("An invented housing repair scheme retained in an inactive state to "
                + "demonstrate that closed schemes do not accept new applications.");
        coastal.setEligibilityCriteria("Applicants must be adults resident in the listed coastal "
                + "districts. The scheme window is closed in this demonstration.");
        coastal.setBenefitDetails("Advisory repair assistance valued up to INR 60,000, recorded as "
                + "a service benefit.");
        addRule(coastal, RuleField.AGE, RuleOperator.BETWEEN, "18", "65",
                "Applicant must be between 18 and 65 years old.", 1);
        addDocumentRequirement(coastal, DocumentTypeCode.IDENTITY_PROOF, "Government photo identity", true, 1);
        addDocumentRequirement(coastal, DocumentTypeCode.LAND_RECORD, "Proof of residence or land record", true, 2);
        coastal.setStatus(SchemeStatus.INACTIVE);
        schemeRepository.save(coastal);

        // ------------------------------------------------------------------
        // Applications deliberately cover every lifecycle state.
        // ------------------------------------------------------------------
        Application a1 = saveApplication("APP-2026-000001", ananya, sunrise,
                ApplicationStatus.DISBURSED, 95);
        a1.setStatus(ApplicationStatus.DISBURSED);
        a1.setSubmittedAt(daysAgo(94));
        a1.setEligibilityResult(EligibilityResult.ELIGIBLE);
        a1.setEligibilityCheckedAt(daysAgo(94));
        a1.setEligibilityDetails("Advisory check: all 3 configured rules matched.");
        a1.setAssignedVerifier(verifier);
        a1.setAssignedOfficer(officer);
        a1.setVerifiedAt(daysAgo(90));
        a1.setVerificationRemarks("Identity, income and bank documents verified against originals.");
        a1.setReviewedAt(daysAgo(85));
        a1.setDecisionRemarks("Approved for two equal instalments.");
        a1.setDecidedBy(officer);
        applicationRepository.save(a1);

        Application a2 = saveApplication("APP-2026-000002", vikram, sunrise,
                ApplicationStatus.SUBMITTED, 3);
        a2.setSubmittedAt(daysAgo(3));
        a2.setEligibilityResult(EligibilityResult.ELIGIBLE);
        a2.setEligibilityCheckedAt(daysAgo(3));
        a2.setEligibilityDetails("Advisory check: all 3 configured rules matched.");
        applicationRepository.save(a2);

        Application a3 = saveApplication("APP-2026-000003", lakshmi, neelgiri,
                ApplicationStatus.UNDER_VERIFICATION, 6);
        a3.setSubmittedAt(daysAgo(6));
        a3.setEligibilityResult(EligibilityResult.ELIGIBLE);
        a3.setEligibilityCheckedAt(daysAgo(6));
        a3.setEligibilityDetails("Advisory check: all 2 configured rules matched.");
        a3.setAssignedVerifier(verifier);
        applicationRepository.save(a3);

        Application a4 = saveApplication("APP-2026-000004", arjun, greenValley,
                ApplicationStatus.NEEDS_CORRECTION, 9);
        a4.setSubmittedAt(daysAgo(9));
        a4.setEligibilityResult(EligibilityResult.ELIGIBLE);
        a4.setEligibilityCheckedAt(daysAgo(9));
        a4.setEligibilityDetails("Advisory check: all 3 configured rules matched.");
        a4.setAssignedVerifier(verifier);
        a4.setCorrectionCount(1);
        a4.setVerificationRemarks("Correction requested: income certificate is not readable.");
        applicationRepository.save(a4);

        Application a5 = saveApplication("APP-2026-000005", fatima, sakura,
                ApplicationStatus.VERIFIED, 12);
        a5.setSubmittedAt(daysAgo(12));
        a5.setEligibilityResult(EligibilityResult.ELIGIBLE);
        a5.setEligibilityCheckedAt(daysAgo(12));
        a5.setEligibilityDetails("Advisory check: all 3 configured rules matched.");
        a5.setAssignedVerifier(verifier);
        a5.setVerifiedAt(daysAgo(4));
        a5.setVerificationRemarks("All mandatory documents verified.");
        applicationRepository.save(a5);

        Application a6 = saveApplication("APP-2026-000006", arjun, harbour,
                ApplicationStatus.UNDER_REVIEW, 15);
        a6.setSubmittedAt(daysAgo(15));
        a6.setEligibilityResult(EligibilityResult.ELIGIBLE);
        a6.setEligibilityCheckedAt(daysAgo(15));
        a6.setEligibilityDetails("Advisory check: all 2 configured rules matched.");
        a6.setAssignedVerifier(verifier);
        a6.setAssignedOfficer(officer);
        a6.setVerifiedAt(daysAgo(5));
        a6.setVerificationRemarks("Documents verified; forwarded for decision.");
        applicationRepository.save(a6);

        Application a7 = saveApplication("APP-2026-000007", divya, greenValley,
                ApplicationStatus.APPROVED, 18);
        a7.setSubmittedAt(daysAgo(18));
        a7.setEligibilityResult(EligibilityResult.ELIGIBLE);
        a7.setEligibilityCheckedAt(daysAgo(18));
        a7.setEligibilityDetails("Advisory check: all 3 configured rules matched.");
        a7.setAssignedVerifier(verifier);
        a7.setAssignedOfficer(officer);
        a7.setVerifiedAt(daysAgo(12));
        a7.setVerificationRemarks("Student enrolment and income documents verified.");
        a7.setReviewedAt(daysAgo(7));
        a7.setDecisionRemarks("Approved for the current academic year.");
        a7.setDecidedBy(officer);
        applicationRepository.save(a7);

        Application a8 = saveApplication("APP-2026-000008", suresh, neelgiri,
                ApplicationStatus.REJECTED, 21);
        a8.setSubmittedAt(daysAgo(21));
        a8.setEligibilityResult(EligibilityResult.ELIGIBLE);
        a8.setEligibilityCheckedAt(daysAgo(21));
        a8.setEligibilityDetails("Advisory check: all 2 configured rules matched.");
        a8.setAssignedVerifier(verifier);
        a8.setAssignedOfficer(officer);
        a8.setVerifiedAt(daysAgo(16));
        a8.setVerificationRemarks("Documents submitted, but the income figure could not be confirmed.");
        a8.setReviewedAt(daysAgo(14));
        a8.setDecisionRemarks("Rejected: the income certificate did not match the declared annual "
                + "income after manual verification.");
        a8.setDecidedBy(officer);
        applicationRepository.save(a8);

        Application a9 = saveApplication("APP-2026-000009", priyanka, sakura,
                ApplicationStatus.DRAFT, 1);
        a9.setEligibilityResult(EligibilityResult.NOT_EVALUATED);
        applicationRepository.save(a9);

        Application a10 = saveApplication("APP-2026-000010", irfan, sunrise,
                ApplicationStatus.PENDING_DISBURSEMENT, 7);
        a10.setSubmittedAt(daysAgo(7));
        a10.setEligibilityResult(EligibilityResult.ELIGIBLE);
        a10.setEligibilityCheckedAt(daysAgo(7));
        a10.setEligibilityDetails("Advisory check: all 3 configured rules matched.");
        a10.setAssignedVerifier(verifier);
        a10.setAssignedOfficer(officer);
        a10.setVerifiedAt(daysAgo(3));
        a10.setVerificationRemarks("Documents verified.");
        a10.setReviewedAt(daysAgo(2));
        a10.setDecisionRemarks("Approved; awaiting disbursement.");
        a10.setDecidedBy(officer);
        applicationRepository.save(a10);

        Application a11 = saveApplication("APP-2026-000011", ananya, harbour,
                ApplicationStatus.CLOSED, 120);
        a11.setSubmittedAt(daysAgo(119));
        a11.setEligibilityResult(EligibilityResult.ELIGIBLE);
        a11.setEligibilityCheckedAt(daysAgo(119));
        a11.setEligibilityDetails("Advisory check: all 2 configured rules matched.");
        a11.setAssignedVerifier(verifier);
        a11.setAssignedOfficer(officer);
        a11.setVerifiedAt(daysAgo(115));
        a11.setVerificationRemarks("Documents verified.");
        a11.setReviewedAt(daysAgo(110));
        a11.setDecisionRemarks("Kit issued and the application was closed.");
        a11.setDecidedBy(officer);
        applicationRepository.save(a11);

        Application a12 = saveApplication("APP-2026-000012", vikram, neelgiri,
                ApplicationStatus.WITHDRAWN, 40);
        a12.setSubmittedAt(daysAgo(40));
        a12.setEligibilityResult(EligibilityResult.INELIGIBLE);
        a12.setEligibilityCheckedAt(daysAgo(40));
        a12.setEligibilityDetails("Advisory check: rule 1 failed (applicant is under 60).");
        applicationRepository.save(a12);

        Application a13 = saveApplication("APP-2026-000013", fatima, sunrise,
                ApplicationStatus.PARTIALLY_DISBURSED, 30);
        a13.setSubmittedAt(daysAgo(30));
        a13.setEligibilityResult(EligibilityResult.ELIGIBLE);
        a13.setEligibilityCheckedAt(daysAgo(30));
        a13.setEligibilityDetails("Advisory check: all 3 configured rules matched.");
        a13.setAssignedVerifier(verifier);
        a13.setAssignedOfficer(officer);
        a13.setVerifiedAt(daysAgo(25));
        a13.setVerificationRemarks("Documents verified.");
        a13.setReviewedAt(daysAgo(22));
        a13.setDecisionRemarks("Approved for two instalments; second instalment pending.");
        a13.setDecidedBy(officer);
        applicationRepository.save(a13);

        Application a14 = saveApplication("APP-2026-000014", rohan, harbour,
                ApplicationStatus.CANCELLED, 35);
        a14.setEligibilityResult(EligibilityResult.NOT_EVALUATED);
        applicationRepository.save(a14);

        // ------------------------------------------------------------------
        // Timeline entries (append-only history)
        // ------------------------------------------------------------------
        seedHistory(a1, ananya, verifier, officer, disbursement, deo, 95);
        seedHistory(a2, vikram, verifier, officer, disbursement, deo, 3);
        seedHistory(a3, lakshmi, verifier, officer, disbursement, deo, 6);
        seedHistory(a4, arjun, verifier, officer, disbursement, deo, 9);
        seedHistory(a5, fatima, verifier, officer, disbursement, deo, 12);
        seedHistory(a6, arjun, verifier, officer, disbursement, deo, 15);
        seedHistory(a7, divya, verifier, officer, disbursement, deo, 18);
        seedHistory(a8, suresh, verifier, officer, disbursement, deo, 21);
        seedHistory(a9, priyanka, verifier, officer, disbursement, deo, 1);
        seedHistory(a10, irfan, verifier, officer, disbursement, deo, 7);
        seedHistory(a11, ananya, verifier, officer, disbursement, deo, 120);
        seedHistory(a12, vikram, verifier, officer, disbursement, deo, 40);
        seedHistory(a13, fatima, verifier, officer, disbursement, deo, 30);
        seedHistory(a14, rohan, verifier, officer, disbursement, deo, 35);

        // ------------------------------------------------------------------
        // Documents (metadata plus a tiny placeholder file on disk)
        // ------------------------------------------------------------------
        addDocument(a1, DocumentTypeCode.IDENTITY_PROOF, "identity-proof", DocumentStatus.VERIFIED,
                1, true, beneficiaryOneUser, verifier, 94, null);
        addDocument(a1, DocumentTypeCode.INCOME_CERTIFICATE, "income-certificate",
                DocumentStatus.VERIFIED, 1, true, beneficiaryOneUser, verifier, 94, null);
        addDocument(a1, DocumentTypeCode.BANK_PASSBOOK, "bank-passbook", DocumentStatus.VERIFIED,
                1, true, beneficiaryOneUser, verifier, 94, null);

        addDocument(a2, DocumentTypeCode.IDENTITY_PROOF, "identity-proof", DocumentStatus.PENDING,
                1, true, beneficiaryTwoUser, null, 3, null);
        addDocument(a2, DocumentTypeCode.INCOME_CERTIFICATE, "income-certificate",
                DocumentStatus.PENDING, 1, true, beneficiaryTwoUser, null, 3, null);
        addDocument(a2, DocumentTypeCode.BANK_PASSBOOK, "bank-passbook", DocumentStatus.PENDING,
                1, true, beneficiaryTwoUser, null, 3, null);

        addDocument(a3, DocumentTypeCode.IDENTITY_PROOF, "identity-proof", DocumentStatus.VERIFIED,
                1, true, deo, verifier, 6, null);
        addDocument(a3, DocumentTypeCode.INCOME_CERTIFICATE, "income-certificate",
                DocumentStatus.PENDING, 1, true, deo, null, 6, null);
        addDocument(a3, DocumentTypeCode.PHOTO, "passport-photo", DocumentStatus.PENDING,
                1, true, deo, null, 6, null);

        addDocument(a4, DocumentTypeCode.IDENTITY_PROOF, "identity-proof-v1",
                DocumentStatus.SUPERSEDED, 1, false, deo, verifier, 9, null);
        addDocument(a4, DocumentTypeCode.IDENTITY_PROOF, "identity-proof-v2",
                DocumentStatus.VERIFIED, 2, true, deo, verifier, 8, null);
        addDocument(a4, DocumentTypeCode.INCOME_CERTIFICATE, "income-certificate",
                DocumentStatus.REJECTED, 1, true, deo, verifier, 8,
                "The scanned certificate is illegible; a clearer copy is required.");
        addDocument(a4, DocumentTypeCode.STUDENT_PROOF, "student-enrolment",
                DocumentStatus.PENDING, 1, true, deo, null, 9, null);
        addDocument(a4, DocumentTypeCode.BANK_PASSBOOK, "bank-passbook",
                DocumentStatus.PENDING, 1, true, deo, null, 9, null);

        addDocument(a5, DocumentTypeCode.IDENTITY_PROOF, "identity-proof", DocumentStatus.VERIFIED,
                1, true, deo, verifier, 12, null);
        addDocument(a5, DocumentTypeCode.BANK_PASSBOOK, "bank-passbook", DocumentStatus.VERIFIED,
                1, true, deo, verifier, 12, null);
        addDocument(a5, DocumentTypeCode.RESIDENCE_PROOF, "residence-proof",
                DocumentStatus.VERIFIED, 1, true, deo, verifier, 12, null);

        addDocument(a6, DocumentTypeCode.IDENTITY_PROOF, "identity-proof", DocumentStatus.VERIFIED,
                1, true, deo, verifier, 15, null);
        addDocument(a6, DocumentTypeCode.INCOME_CERTIFICATE, "income-certificate",
                DocumentStatus.VERIFIED, 1, true, deo, verifier, 15, null);
        addDocument(a6, DocumentTypeCode.RESIDENCE_PROOF, "residence-proof",
                DocumentStatus.VERIFIED, 1, true, deo, verifier, 15, null);

        addDocument(a7, DocumentTypeCode.IDENTITY_PROOF, "identity-proof", DocumentStatus.VERIFIED,
                1, true, deo, verifier, 18, null);
        addDocument(a7, DocumentTypeCode.INCOME_CERTIFICATE, "income-certificate",
                DocumentStatus.VERIFIED, 1, true, deo, verifier, 18, null);
        addDocument(a7, DocumentTypeCode.STUDENT_PROOF, "student-enrolment",
                DocumentStatus.VERIFIED, 1, true, deo, verifier, 18, null);
        addDocument(a7, DocumentTypeCode.BANK_PASSBOOK, "bank-passbook", DocumentStatus.VERIFIED,
                1, true, deo, verifier, 18, null);

        addDocument(a8, DocumentTypeCode.IDENTITY_PROOF, "identity-proof", DocumentStatus.VERIFIED,
                1, true, deo, verifier, 21, null);
        addDocument(a8, DocumentTypeCode.INCOME_CERTIFICATE, "income-certificate",
                DocumentStatus.REJECTED, 1, true, deo, verifier, 21,
                "Declared income does not match the certificate.");

        addDocument(a10, DocumentTypeCode.IDENTITY_PROOF, "identity-proof",
                DocumentStatus.VERIFIED, 1, true, deo, verifier, 7, null);
        addDocument(a10, DocumentTypeCode.INCOME_CERTIFICATE, "income-certificate",
                DocumentStatus.VERIFIED, 1, true, deo, verifier, 7, null);
        addDocument(a10, DocumentTypeCode.BANK_PASSBOOK, "bank-passbook",
                DocumentStatus.VERIFIED, 1, true, deo, verifier, 7, null);

        addDocument(a11, DocumentTypeCode.IDENTITY_PROOF, "identity-proof",
                DocumentStatus.VERIFIED, 1, true, beneficiaryOneUser, verifier, 119, null);
        addDocument(a11, DocumentTypeCode.INCOME_CERTIFICATE, "income-certificate",
                DocumentStatus.VERIFIED, 1, true, beneficiaryOneUser, verifier, 119, null);
        addDocument(a11, DocumentTypeCode.RESIDENCE_PROOF, "residence-proof",
                DocumentStatus.VERIFIED, 1, true, beneficiaryOneUser, verifier, 119, null);

        addDocument(a13, DocumentTypeCode.IDENTITY_PROOF, "identity-proof",
                DocumentStatus.VERIFIED, 1, true, deo, verifier, 30, null);
        addDocument(a13, DocumentTypeCode.INCOME_CERTIFICATE, "income-certificate",
                DocumentStatus.VERIFIED, 1, true, deo, verifier, 30, null);
        addDocument(a13, DocumentTypeCode.BANK_PASSBOOK, "bank-passbook",
                DocumentStatus.VERIFIED, 1, true, deo, verifier, 30, null);

        // ------------------------------------------------------------------
        // Disbursements
        // ------------------------------------------------------------------
        recordBenefit(a1, 1, BenefitType.CASH, "12500.00", daysAgo(60).atZone(
                java.time.ZoneOffset.UTC).toLocalDate(), PaymentStatus.COMPLETED,
                "PAY-DEMO-2026-0001", "First instalment.", disbursement);
        recordBenefit(a1, 2, BenefitType.CASH, "12500.00", daysAgo(30).atZone(
                java.time.ZoneOffset.UTC).toLocalDate(), PaymentStatus.COMPLETED,
                "PAY-DEMO-2026-0002", "Final instalment.", disbursement);
        recordBenefit(a11, 1, BenefitType.KIT, "12000.00", daysAgo(111).atZone(
                java.time.ZoneOffset.UTC).toLocalDate(), PaymentStatus.COMPLETED,
                "KIT-DEMO-2026-0001", "Tool kit issued.", disbursement);
        recordBenefit(a13, 1, BenefitType.CASH, "12500.00", daysAgo(20).atZone(
                java.time.ZoneOffset.UTC).toLocalDate(), PaymentStatus.COMPLETED,
                "PAY-DEMO-2026-0003", "First instalment.", disbursement);
        recordBenefit(a13, 2, BenefitType.CASH, "12500.00", daysAgo(-5).atZone(
                java.time.ZoneOffset.UTC).toLocalDate(), PaymentStatus.PENDING,
                null, "Scheduled second instalment.", disbursement);

        // ------------------------------------------------------------------
        // Notifications
        // ------------------------------------------------------------------
        notify(beneficiaryOneUser, NotificationType.APPLICATION_APPROVED,
                "Application approved", "Your Sunrise Rural Livelihood Grant application was approved.",
                "Application", a1.getId(), true);
        notify(beneficiaryOneUser, NotificationType.DISBURSEMENT_RECORDED,
                "Disbursement recorded", "The final instalment of INR 12,500 was recorded for application "
                        + a1.getApplicationNo() + ".", "Application", a1.getId(), false);
        notify(beneficiaryOneUser, NotificationType.SYSTEM,
                "Application closed", "Your Harbour Skills Equipment Support application has been closed.",
                "Application", a11.getId(), true);
        notify(beneficiaryTwoUser, NotificationType.APPLICATION_SUBMITTED,
                "Application submitted", "Application " + a2.getApplicationNo()
                        + " was submitted and is waiting for verification.", "Application", a2.getId(), true);
        notify(beneficiaryTwoUser, NotificationType.SYSTEM,
                "Application withdrawn", "Application " + a12.getApplicationNo()
                        + " was withdrawn at your request.", "Application", a12.getId(), true);

        notify(verifier, NotificationType.APPLICATION_SUBMITTED, "New verification task",
                "Application " + a3.getApplicationNo() + " is assigned to you.",
                "Application", a3.getId(), false);
        notify(verifier, NotificationType.CORRECTION_REQUESTED, "Correction recorded",
                "Application " + a4.getApplicationNo() + " is awaiting a replacement document.",
                "Application", a4.getId(), false);

        notify(officer, NotificationType.APPLICATION_VERIFIED, "Verified application ready",
                "Application " + a5.getApplicationNo() + " has been verified and needs review.",
                "Application", a5.getId(), false);
        notify(officer, NotificationType.SYSTEM, "Queue reminder",
                "Application " + a6.getApplicationNo() + " is under review.", "Application",
                a6.getId(), true);

        notify(disbursement, NotificationType.APPLICATION_APPROVED, "Payment pending",
                "Application " + a7.getApplicationNo() + " is approved and awaiting disbursement.",
                "Application", a7.getId(), false);
        notify(disbursement, NotificationType.APPLICATION_APPROVED, "Payment pending",
                "Application " + a10.getApplicationNo() + " is approved and awaiting disbursement.",
                "Application", a10.getId(), false);

        notify(reportOfficer, NotificationType.SYSTEM, "Reporting ready",
                "The demonstration data set is loaded; reports can be explored.", null, null, false);
        notify(deo, NotificationType.SYSTEM, "Beneficiary register refreshed",
                "Ten fictional beneficiary records are available for demonstration.", null, null, true);
        notify(admin, NotificationType.SYSTEM, "Demo data loaded",
                "Fictional schemes, users, applications and disbursements were seeded successfully.",
                null, null, true);

        // ------------------------------------------------------------------
        // Audit trail
        // ------------------------------------------------------------------
        audit(admin, AuditAction.USER_CREATED, "UserAccount", admin.getId(), "admin");
        audit(admin, AuditAction.USER_CREATED, "UserAccount", officer.getId(), "officer");
        audit(admin, AuditAction.USER_CREATED, "UserAccount", verifier.getId(), "verifier");
        audit(admin, AuditAction.USER_CREATED, "UserAccount", disbursement.getId(), "disbursement");
        audit(admin, AuditAction.USER_CREATED, "UserAccount", deo.getId(), "deo");
        audit(admin, AuditAction.USER_CREATED, "UserAccount", beneficiaryOneUser.getId(), "beneficiary1");
        audit(admin, AuditAction.USER_CREATED, "UserAccount", beneficiaryTwoUser.getId(), "beneficiary2");
        audit(admin, AuditAction.SCHEME_CREATED, "Scheme", sunrise.getId(), sunrise.getSchemeCode());
        audit(admin, AuditAction.SCHEME_CREATED, "Scheme", greenValley.getId(), greenValley.getSchemeCode());
        audit(admin, AuditAction.SCHEME_CREATED, "Scheme", harbour.getId(), harbour.getSchemeCode());
        audit(admin, AuditAction.BENEFICIARY_CREATED, "Beneficiary", ananya.getId(), ananya.getBeneficiaryCode());
        audit(officer, AuditAction.VERIFICATION_COMPLETED, "Application", a5.getId(), a5.getApplicationNo());
        audit(officer, AuditAction.DECISION_APPROVED, "Application", a7.getId(), a7.getApplicationNo());
        audit(disbursement, AuditAction.DISBURSEMENT_RECORDED, "Application", a1.getId(), a1.getApplicationNo());
        audit(disbursement, AuditAction.DISBURSEMENT_RECORDED, "Application", a13.getId(), a13.getApplicationNo());

        log.info("Demo seed complete: 8 users, 10 beneficiaries, 6 schemes, 14 applications, "
                + "5 disbursement records.");
    }

    // ----------------------------------------------------------------------
    // Roles and users
    // ----------------------------------------------------------------------

    private Map<RoleCode, Role> ensureRoles() {
        Map<RoleCode, Role> roles = new EnumMap<>(RoleCode.class);
        for (RoleCode code : RoleCode.values()) {
            Role role = roleRepository.findByCode(code)
                    .orElseGet(() -> roleRepository.save(
                            new Role(code, displayName(code), roleDescription(code))));
            roles.put(code, role);
        }
        return roles;
    }

    /**
     * Creates any missing system settings. This runs on every start so that new
     * keys are added to an existing database; values already set by an
     * administrator are never overwritten.
     */
    private void ensureSettings() {
        setting("application.number.prefix", "APP-2026", SettingValueType.STRING,
                "Prefix used when generating application numbers.");
        setting("documents.max.size.mb", "5", SettingValueType.INT,
                "Maximum upload size per document, in megabytes.");
        setting("documents.allowed.extensions", "pdf,jpg,jpeg,png", SettingValueType.STRING,
                "File extensions accepted for uploaded documents.");
        setting("eligibility.advisory.notice",
                "Automated eligibility results are advisory only and are not an official decision.",
                SettingValueType.STRING,
                "Notice shown wherever an automated eligibility result is displayed.");
        setting("applications.eligibility-blocking-enabled", "true", SettingValueType.BOOLEAN,
                "Whether an advisory INELIGIBLE result blocks submission.");
        setting("session.idle.timeout.minutes", "30", SettingValueType.INT,
                "Idle session timeout in minutes.");
        setting("notifications.poll.interval.seconds", "30", SettingValueType.INT,
                "How often the notification badge polls for unread messages.");
        setting("security.max.failed.logins", "5", SettingValueType.INT,
                "Failed sign-in attempts allowed before a temporary lock.");
        setting("security.lock.duration.minutes", "15", SettingValueType.INT,
                "How long a temporary sign-in lock lasts, in minutes.");
        setting("auth.self-registration-enabled", "true", SettingValueType.BOOLEAN,
                "Whether public beneficiary self-registration is open.");
        setting("reports.export.max.rows", "10000", SettingValueType.INT,
                "Maximum number of rows a CSV export may contain.");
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

    private static String roleDescription(RoleCode code) {
        return switch (code) {
            case BENEFICIARY -> "Citizen who applies for schemes and tracks applications.";
            case DATA_ENTRY_OPERATOR -> "Registers and maintains beneficiary records.";
            case VERIFIER -> "Checks uploaded documents and forwards verified applications.";
            case SCHEME_OFFICER -> "Reviews verified applications and records decisions.";
            case DISBURSEMENT_OFFICER -> "Records and updates benefit disbursements.";
            case REPORT_OFFICER -> "Views dashboards and exports operational reports.";
            case ADMINISTRATOR -> "Manages users, roles, schemes and system settings.";
        };
    }

    private UserAccount createUser(Map<RoleCode, Role> roles, String username, String rawPassword,
                                   String fullName, String email, String phone, RoleCode roleCode) {
        UserAccount user = new UserAccount(username, email,
                passwordEncoder.encode(rawPassword), fullName);
        user.setPhone(phone);
        user.addRole(roles.get(roleCode));
        user.setPasswordChangedAt(daysAgo(220));
        user.setLastLoginAt(daysAgo(1));
        return userAccountRepository.save(user);
    }

    private Beneficiary createBeneficiary(String code, String fullName, LocalDate dateOfBirth,
                                          Gender gender, String phone, String email,
                                          String addressLine, String district, String state,
                                          String pincode, String annualIncome,
                                          BeneficiaryCategory category, String occupation,
                                          UserAccount account, UserAccount createdBy,
                                          int registeredDaysAgo) {
        Beneficiary beneficiary = new Beneficiary(code, fullName, dateOfBirth);
        beneficiary.setGender(gender);
        beneficiary.setPhone(phone);
        beneficiary.setEmail(email);
        beneficiary.setAddressLine(addressLine);
        beneficiary.setDistrict(district);
        beneficiary.setState(state);
        beneficiary.setPincode(pincode);
        beneficiary.setAnnualIncome(new BigDecimal(annualIncome));
        beneficiary.setCategory(category);
        beneficiary.setOccupation(occupation);
        beneficiary.setUserAccount(account);
        beneficiary.setCreatedBy(createdBy);
        beneficiary.setRegisteredAt(daysAgo(registeredDaysAgo));
        return beneficiaryRepository.save(beneficiary);
    }

    // ----------------------------------------------------------------------
    // Schemes
    // ----------------------------------------------------------------------

    private Scheme createScheme(String code, String name, BenefitType benefitType,
                                String amount, int maxInstallments, LocalDate openFrom,
                                LocalDate openTo, UserAccount createdBy) {
        Scheme scheme = new Scheme(code, name);
        scheme.setBenefitType(benefitType);
        scheme.setDefaultBenefitAmount(new BigDecimal(amount));
        scheme.setAllowsInstallments(maxInstallments > 1);
        scheme.setMaxInstallments(maxInstallments);
        scheme.setApplicationOpenFrom(openFrom);
        scheme.setApplicationOpenTo(openTo);
        scheme.setStatus(SchemeStatus.ACTIVE);
        scheme.setCreatedBy(createdBy);
        return scheme;
    }

    private void addRule(Scheme scheme, RuleField field, RuleOperator operator, String value1,
                         String value2, String failureMessage, int order) {
        scheme.addEligibilityRule(new SchemeEligibilityRule(
                field, operator, value1, value2, failureMessage, order));
    }

    private void addDocumentRequirement(Scheme scheme, DocumentTypeCode code, String label,
                                        boolean mandatory, int order) {
        scheme.addRequiredDocument(new SchemeRequiredDocument(code, label, mandatory, order));
    }

    // ----------------------------------------------------------------------
    // Applications, history, documents, disbursements
    // ----------------------------------------------------------------------

    private Application saveApplication(String applicationNo, Beneficiary beneficiary, Scheme scheme,
                                        ApplicationStatus status, int createdDaysAgo) {
        Application application = new Application(applicationNo, beneficiary, scheme);
        application.setStatus(status);
        application.setBeneficiarySnapshot(buildSnapshot(beneficiary));
        application.setCreatedAt(daysAgo(createdDaysAgo));
        application.setUpdatedAt(daysAgo(createdDaysAgo));
        return applicationRepository.save(application);
    }

    private String buildSnapshot(Beneficiary beneficiary) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("fullName", beneficiary.getFullName());
        snapshot.put("dateOfBirth", beneficiary.getDateOfBirth().toString());
        snapshot.put("gender", beneficiary.getGender().name());
        snapshot.put("phone", beneficiary.getPhone());
        snapshot.put("email", beneficiary.getEmail());
        snapshot.put("addressLine", beneficiary.getAddressLine());
        snapshot.put("district", beneficiary.getDistrict());
        snapshot.put("state", beneficiary.getState());
        snapshot.put("pincode", beneficiary.getPincode());
        snapshot.put("annualIncome", beneficiary.getAnnualIncome().toPlainString());
        snapshot.put("category", beneficiary.getCategory().name());
        snapshot.put("occupation", beneficiary.getOccupation());
        snapshot.put("capturedAt", Instant.now().truncatedTo(ChronoUnit.SECONDS).toString());
        try {
            return objectMapper.writeValueAsString(snapshot);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Unable to serialise beneficiary snapshot", ex);
        }
    }

    /**
     * Writes a plausible timeline for a seeded application. Rows follow the
     * status chain of the final state; they are illustrations of the workflow,
     * not a replay of every internal service call.
     */
    private void seedHistory(Application application, Beneficiary beneficiary,
                             UserAccount verifier, UserAccount officer,
                             UserAccount disbursement, UserAccount dataEntry,
                             int createdDaysAgo) {
        UserAccount applicant = beneficiary.getUserAccount();
        RoleCode applicantRole = applicant != null ? RoleCode.BENEFICIARY
                : RoleCode.DATA_ENTRY_OPERATOR;
        UserAccount creator = applicant != null ? applicant : dataEntry;

        switch (application.getStatus()) {
            case DRAFT -> addEvent(application, null, ApplicationStatus.DRAFT,
                    ApplicationAction.CREATED, creator, applicantRole,
                    "Draft created by the applicant.", createdDaysAgo);
            case SUBMITTED -> {
                addEvent(application, null, ApplicationStatus.DRAFT, ApplicationAction.CREATED,
                        creator, applicantRole, "Draft created.", createdDaysAgo);
                addEvent(application, ApplicationStatus.DRAFT, ApplicationStatus.SUBMITTED,
                        ApplicationAction.SUBMITTED, applicant, applicantRole,
                        "Application submitted with documents.", createdDaysAgo);
            }
            case UNDER_VERIFICATION -> {
                addEvent(application, null, ApplicationStatus.DRAFT, ApplicationAction.CREATED,
                        creator, applicantRole, "Draft created.", createdDaysAgo);
                addEvent(application, ApplicationStatus.DRAFT, ApplicationStatus.SUBMITTED,
                        ApplicationAction.SUBMITTED, applicant, applicantRole,
                        "Application submitted.", createdDaysAgo);
                addEvent(application, ApplicationStatus.SUBMITTED,
                        ApplicationStatus.UNDER_VERIFICATION,
                        ApplicationAction.CLAIMED_FOR_VERIFICATION, verifier, RoleCode.VERIFIER,
                        "Self-claimed from the verification queue.", createdDaysAgo - 1);
            }
            case NEEDS_CORRECTION -> {
                addEvent(application, null, ApplicationStatus.DRAFT, ApplicationAction.CREATED,
                        creator, applicantRole, "Draft created.", createdDaysAgo);
                addEvent(application, ApplicationStatus.DRAFT, ApplicationStatus.SUBMITTED,
                        ApplicationAction.SUBMITTED, applicant, applicantRole,
                        "Application submitted.", createdDaysAgo);
                addEvent(application, ApplicationStatus.SUBMITTED,
                        ApplicationStatus.UNDER_VERIFICATION,
                        ApplicationAction.CLAIMED_FOR_VERIFICATION, verifier, RoleCode.VERIFIER,
                        "Claimed for verification.", createdDaysAgo - 1);
                addEvent(application, ApplicationStatus.UNDER_VERIFICATION,
                        ApplicationStatus.NEEDS_CORRECTION, ApplicationAction.CORRECTION_REQUESTED,
                        verifier, RoleCode.VERIFIER,
                        "Income certificate is illegible; replacement requested.", createdDaysAgo - 2);
            }
            case VERIFIED -> {
                addEvent(application, null, ApplicationStatus.DRAFT, ApplicationAction.CREATED,
                        creator, applicantRole, "Draft created.", createdDaysAgo);
                addEvent(application, ApplicationStatus.DRAFT, ApplicationStatus.SUBMITTED,
                        ApplicationAction.SUBMITTED, applicant, applicantRole,
                        "Application submitted.", createdDaysAgo);
                addEvent(application, ApplicationStatus.SUBMITTED,
                        ApplicationStatus.UNDER_VERIFICATION,
                        ApplicationAction.CLAIMED_FOR_VERIFICATION, verifier, RoleCode.VERIFIER,
                        "Claimed for verification.", createdDaysAgo - 1);
                addEvent(application, ApplicationStatus.UNDER_VERIFICATION,
                        ApplicationStatus.VERIFIED, ApplicationAction.VERIFIED, verifier,
                        RoleCode.VERIFIER, "All mandatory documents verified.", createdDaysAgo - 3);
            }
            case UNDER_REVIEW -> {
                addEvent(application, null, ApplicationStatus.DRAFT, ApplicationAction.CREATED,
                        creator, applicantRole, "Draft created.", createdDaysAgo);
                addEvent(application, ApplicationStatus.DRAFT, ApplicationStatus.SUBMITTED,
                        ApplicationAction.SUBMITTED, applicant, applicantRole,
                        "Application submitted.", createdDaysAgo);
                addEvent(application, ApplicationStatus.SUBMITTED,
                        ApplicationStatus.UNDER_VERIFICATION,
                        ApplicationAction.CLAIMED_FOR_VERIFICATION, verifier, RoleCode.VERIFIER,
                        "Claimed for verification.", createdDaysAgo - 1);
                addEvent(application, ApplicationStatus.UNDER_VERIFICATION,
                        ApplicationStatus.VERIFIED, ApplicationAction.VERIFIED, verifier,
                        RoleCode.VERIFIER, "Documents verified.", createdDaysAgo - 4);
                addEvent(application, ApplicationStatus.VERIFIED, ApplicationStatus.UNDER_REVIEW,
                        ApplicationAction.CLAIMED_FOR_REVIEW, officer, RoleCode.SCHEME_OFFICER,
                        "Claimed for review.", createdDaysAgo - 5);
            }
            case APPROVED -> {
                addEvent(application, null, ApplicationStatus.DRAFT, ApplicationAction.CREATED,
                        creator, applicantRole, "Draft created.", createdDaysAgo);
                addEvent(application, ApplicationStatus.DRAFT, ApplicationStatus.SUBMITTED,
                        ApplicationAction.SUBMITTED, applicant, applicantRole,
                        "Application submitted.", createdDaysAgo);
                addEvent(application, ApplicationStatus.SUBMITTED,
                        ApplicationStatus.UNDER_VERIFICATION,
                        ApplicationAction.CLAIMED_FOR_VERIFICATION, verifier, RoleCode.VERIFIER,
                        "Claimed for verification.", createdDaysAgo - 1);
                addEvent(application, ApplicationStatus.UNDER_VERIFICATION,
                        ApplicationStatus.VERIFIED, ApplicationAction.VERIFIED, verifier,
                        RoleCode.VERIFIER, "Documents verified.", createdDaysAgo - 4);
                addEvent(application, ApplicationStatus.VERIFIED, ApplicationStatus.UNDER_REVIEW,
                        ApplicationAction.CLAIMED_FOR_REVIEW, officer, RoleCode.SCHEME_OFFICER,
                        "Claimed for review.", createdDaysAgo - 5);
                addEvent(application, ApplicationStatus.UNDER_REVIEW, ApplicationStatus.APPROVED,
                        ApplicationAction.APPROVED, officer, RoleCode.SCHEME_OFFICER,
                        "Approved after review.", createdDaysAgo - 7);
            }
            case REJECTED -> {
                addEvent(application, null, ApplicationStatus.DRAFT, ApplicationAction.CREATED,
                        creator, applicantRole, "Draft created.", createdDaysAgo);
                addEvent(application, ApplicationStatus.DRAFT, ApplicationStatus.SUBMITTED,
                        ApplicationAction.SUBMITTED, applicant, applicantRole,
                        "Application submitted.", createdDaysAgo);
                addEvent(application, ApplicationStatus.SUBMITTED,
                        ApplicationStatus.UNDER_VERIFICATION,
                        ApplicationAction.CLAIMED_FOR_VERIFICATION, verifier, RoleCode.VERIFIER,
                        "Claimed for verification.", createdDaysAgo - 1);
                addEvent(application, ApplicationStatus.UNDER_VERIFICATION,
                        ApplicationStatus.VERIFIED, ApplicationAction.VERIFIED, verifier,
                        RoleCode.VERIFIER, "Documents verified.", createdDaysAgo - 4);
                addEvent(application, ApplicationStatus.VERIFIED, ApplicationStatus.UNDER_REVIEW,
                        ApplicationAction.CLAIMED_FOR_REVIEW, officer, RoleCode.SCHEME_OFFICER,
                        "Claimed for review.", createdDaysAgo - 5);
                addEvent(application, ApplicationStatus.UNDER_REVIEW, ApplicationStatus.REJECTED,
                        ApplicationAction.REJECTED, officer, RoleCode.SCHEME_OFFICER,
                        "Rejected: income could not be confirmed.", createdDaysAgo - 7);
            }
            case PENDING_DISBURSEMENT -> {
                addEvent(application, null, ApplicationStatus.DRAFT, ApplicationAction.CREATED,
                        creator, applicantRole, "Draft created.", createdDaysAgo);
                addEvent(application, ApplicationStatus.DRAFT, ApplicationStatus.SUBMITTED,
                        ApplicationAction.SUBMITTED, applicant, applicantRole,
                        "Application submitted.", createdDaysAgo);
                addEvent(application, ApplicationStatus.SUBMITTED,
                        ApplicationStatus.UNDER_VERIFICATION,
                        ApplicationAction.CLAIMED_FOR_VERIFICATION, verifier, RoleCode.VERIFIER,
                        "Claimed for verification.", createdDaysAgo - 1);
                addEvent(application, ApplicationStatus.UNDER_VERIFICATION,
                        ApplicationStatus.VERIFIED, ApplicationAction.VERIFIED, verifier,
                        RoleCode.VERIFIER, "Documents verified.", createdDaysAgo - 3);
                addEvent(application, ApplicationStatus.VERIFIED, ApplicationStatus.UNDER_REVIEW,
                        ApplicationAction.CLAIMED_FOR_REVIEW, officer, RoleCode.SCHEME_OFFICER,
                        "Claimed for review.", createdDaysAgo - 4);
                addEvent(application, ApplicationStatus.UNDER_REVIEW, ApplicationStatus.APPROVED,
                        ApplicationAction.APPROVED, officer, RoleCode.SCHEME_OFFICER,
                        "Approved after review.", createdDaysAgo - 5);
                addEvent(application, ApplicationStatus.APPROVED,
                        ApplicationStatus.PENDING_DISBURSEMENT, ApplicationAction.APPROVED,
                        officer, RoleCode.SCHEME_OFFICER, "Queued for disbursement.",
                        createdDaysAgo - 5);
            }
            case PARTIALLY_DISBURSED, DISBURSED -> {
                addEvent(application, null, ApplicationStatus.DRAFT, ApplicationAction.CREATED,
                        creator, applicantRole, "Draft created.", createdDaysAgo);
                addEvent(application, ApplicationStatus.DRAFT, ApplicationStatus.SUBMITTED,
                        ApplicationAction.SUBMITTED, applicant, applicantRole,
                        "Application submitted.", createdDaysAgo);
                addEvent(application, ApplicationStatus.SUBMITTED,
                        ApplicationStatus.UNDER_VERIFICATION,
                        ApplicationAction.CLAIMED_FOR_VERIFICATION, verifier, RoleCode.VERIFIER,
                        "Claimed for verification.", createdDaysAgo - 1);
                addEvent(application, ApplicationStatus.UNDER_VERIFICATION,
                        ApplicationStatus.VERIFIED, ApplicationAction.VERIFIED, verifier,
                        RoleCode.VERIFIER, "Documents verified.", createdDaysAgo - 4);
                addEvent(application, ApplicationStatus.VERIFIED, ApplicationStatus.UNDER_REVIEW,
                        ApplicationAction.CLAIMED_FOR_REVIEW, officer, RoleCode.SCHEME_OFFICER,
                        "Claimed for review.", createdDaysAgo - 5);
                addEvent(application, ApplicationStatus.UNDER_REVIEW, ApplicationStatus.APPROVED,
                        ApplicationAction.APPROVED, officer, RoleCode.SCHEME_OFFICER,
                        "Approved after review.", createdDaysAgo - 7);
                int firstPayment = application.getStatus() == ApplicationStatus.DISBURSED
                        ? createdDaysAgo - 35
                        : createdDaysAgo - 10;
                addEvent(application, ApplicationStatus.APPROVED,
                        ApplicationStatus.PENDING_DISBURSEMENT, ApplicationAction.APPROVED,
                        officer, RoleCode.SCHEME_OFFICER,
                        "Approved; queued for disbursement.", firstPayment + 2);
                addEvent(application, ApplicationStatus.PENDING_DISBURSEMENT,
                        ApplicationStatus.PARTIALLY_DISBURSED,
                        ApplicationAction.DISBURSEMENT_RECORDED, disbursement,
                        RoleCode.DISBURSEMENT_OFFICER, "First instalment paid.", firstPayment);
                if (application.getStatus() == ApplicationStatus.DISBURSED) {
                    addEvent(application, ApplicationStatus.PARTIALLY_DISBURSED,
                            ApplicationStatus.DISBURSED, ApplicationAction.DISBURSEMENT_RECORDED,
                            disbursement, RoleCode.DISBURSEMENT_OFFICER,
                            "Final instalment paid.", createdDaysAgo - 65);
                }
            }
            case CLOSED -> {
                addEvent(application, null, ApplicationStatus.DRAFT, ApplicationAction.CREATED,
                        creator, applicantRole, "Draft created.", createdDaysAgo);
                addEvent(application, ApplicationStatus.DRAFT, ApplicationStatus.SUBMITTED,
                        ApplicationAction.SUBMITTED, applicant, applicantRole,
                        "Application submitted.", createdDaysAgo);
                addEvent(application, ApplicationStatus.SUBMITTED,
                        ApplicationStatus.UNDER_VERIFICATION,
                        ApplicationAction.CLAIMED_FOR_VERIFICATION, verifier, RoleCode.VERIFIER,
                        "Claimed for verification.", createdDaysAgo - 1);
                addEvent(application, ApplicationStatus.UNDER_VERIFICATION,
                        ApplicationStatus.VERIFIED, ApplicationAction.VERIFIED, verifier,
                        RoleCode.VERIFIER, "Documents verified.", createdDaysAgo - 4);
                addEvent(application, ApplicationStatus.VERIFIED, ApplicationStatus.UNDER_REVIEW,
                        ApplicationAction.CLAIMED_FOR_REVIEW, officer, RoleCode.SCHEME_OFFICER,
                        "Claimed for review.", createdDaysAgo - 5);
                addEvent(application, ApplicationStatus.UNDER_REVIEW, ApplicationStatus.APPROVED,
                        ApplicationAction.APPROVED, officer, RoleCode.SCHEME_OFFICER,
                        "Approved after review.", createdDaysAgo - 7);
                addEvent(application, ApplicationStatus.APPROVED,
                        ApplicationStatus.PENDING_DISBURSEMENT, ApplicationAction.APPROVED,
                        officer, RoleCode.SCHEME_OFFICER, "Approved; kit queued.",
                        createdDaysAgo - 8);
                addEvent(application, ApplicationStatus.PENDING_DISBURSEMENT,
                        ApplicationStatus.DISBURSED, ApplicationAction.DISBURSEMENT_RECORDED,
                        disbursement, RoleCode.DISBURSEMENT_OFFICER, "Kit delivery confirmed.",
                        createdDaysAgo - 9);
                addEvent(application, ApplicationStatus.DISBURSED, ApplicationStatus.CLOSED,
                        ApplicationAction.CLOSED, officer, RoleCode.SCHEME_OFFICER,
                        "Application closed after delivery.", createdDaysAgo - 10);
            }
            case WITHDRAWN -> {
                addEvent(application, null, ApplicationStatus.DRAFT, ApplicationAction.CREATED,
                        creator, applicantRole, "Draft created.", createdDaysAgo);
                addEvent(application, ApplicationStatus.DRAFT, ApplicationStatus.SUBMITTED,
                        ApplicationAction.SUBMITTED, applicant, applicantRole,
                        "Application submitted.", createdDaysAgo);
                addEvent(application, ApplicationStatus.SUBMITTED, ApplicationStatus.WITHDRAWN,
                        ApplicationAction.WITHDRAWN, applicant, applicantRole,
                        "Withdrawn by the applicant before verification.", createdDaysAgo - 1);
            }
            case CANCELLED -> addEvent(application, null, ApplicationStatus.DRAFT,
                    ApplicationAction.CREATED, creator, applicantRole,
                    "Draft created, then cancelled before submission.", createdDaysAgo);
            default -> addEvent(application, null, ApplicationStatus.DRAFT,
                    ApplicationAction.CREATED, creator, applicantRole,
                    "Application created.", createdDaysAgo);
        }
    }

    private void addEvent(Application application, ApplicationStatus from, ApplicationStatus to,
                          ApplicationAction action, UserAccount actor, RoleCode role,
                          String remarks, int daysAgo) {
        historyRepository.save(new ApplicationHistory(application, from, to, action, remarks,
                actor, role, daysAgo(daysAgo)));
    }

    private Document addDocument(Application application, DocumentTypeCode type, String filenameBase,
                                 DocumentStatus status, int versionNo, boolean current,
                                 UserAccount uploadedBy, UserAccount verifiedBy, int daysAgo,
                                 String remarks) {
        String storedFilename = UUID.randomUUID().toString();
        String relativePath = "demo/" + storedFilename + ".png";
        Path target = uploadRoot.resolve(relativePath).normalize();
        try {
            Files.createDirectories(target.getParent());
            Files.write(target, PLACEHOLDER_PNG);
        } catch (IOException ex) {
            throw new IllegalStateException("Unable to write placeholder document to " + target, ex);
        }

        Document document = new Document(application, type, filenameBase + ".png", storedFilename,
                relativePath, "image/png", PLACEHOLDER_PNG.length, sha256(PLACEHOLDER_PNG),
                uploadedBy);
        document.setStatus(status);
        document.setVersionNo(versionNo);
        document.setCurrent(current);
        document.setCreatedAt(daysAgo(daysAgo));
        if (verifiedBy != null) {
            document.setVerifiedBy(verifiedBy);
            document.setVerifiedAt(daysAgo(daysAgo));
        }
        document.setVerificationRemarks(remarks);
        return documentRepository.save(document);
    }

    private void recordBenefit(Application application, int installmentNo, BenefitType type,
                               String amount, LocalDate disbursementDate, PaymentStatus status,
                               String reference, String remarks, UserAccount recordedBy) {
        Benefit benefit = new Benefit(application, installmentNo, type, new BigDecimal(amount),
                disbursementDate, recordedBy);
        benefit.setPaymentStatus(status);
        benefit.setPaymentReference(reference);
        benefit.setRemarks(remarks);
        benefit.setCreatedAt(daysAgo(1));
        benefitRepository.save(benefit);
    }

    private static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is not available", ex);
        }
    }

    // ----------------------------------------------------------------------
    // Notifications, audit, settings
    // ----------------------------------------------------------------------

    private void notify(UserAccount user, NotificationType type, String title, String message,
                        String relatedEntityType, Long relatedEntityId, boolean read) {
        Notification notification = new Notification(user, type, title, message,
                relatedEntityType, relatedEntityId);
        if (read) {
            notification.markRead();
        }
        notificationRepository.save(notification);
    }

    private void audit(UserAccount actor, AuditAction action, String entityType, Long entityId,
                       String newValue) {
        auditEventRepository.save(new AuditEvent(actor, actor.getUsername(), action, entityType,
                entityId == null ? null : entityId.toString(), null, newValue,
                "127.0.0.1", "GSBMS demo seeder"));
    }

    private void setting(String key, String value, SettingValueType type, String description) {
        if (systemSettingRepository.existsById(key)) {
            return;
        }
        systemSettingRepository.save(new SystemSetting(key, value, type, description));
    }

    private static Instant daysAgo(int days) {
        return Instant.now().minus(days, ChronoUnit.DAYS);
    }
}