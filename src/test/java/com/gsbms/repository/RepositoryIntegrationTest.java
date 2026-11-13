package com.gsbms.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.gsbms.domain.enums.ApplicationStatus;
import com.gsbms.domain.enums.AuditAction;
import com.gsbms.domain.enums.BeneficiaryCategory;
import com.gsbms.domain.enums.BenefitType;
import com.gsbms.domain.enums.DocumentStatus;
import com.gsbms.domain.enums.DocumentTypeCode;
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
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;

/**
 * Round-trips each aggregate through the persistence layer and exercises the
 * query methods the service layer will rely on. Runs against H2 in MySQL mode.
 */
@DataJpaTest
@ActiveProfiles("test")
class RepositoryIntegrationTest {

    private static final String BCrypt_SHAPED_HASH = "$2a$12$" + "x".repeat(53);

    @Autowired
    private RoleRepository roleRepository;
    @Autowired
    private UserAccountRepository userAccountRepository;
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
    private BenefitRepository benefitRepository;
    @Autowired
    private NotificationRepository notificationRepository;
    @Autowired
    private AuditEventRepository auditEventRepository;
    @Autowired
    private SystemSettingRepository systemSettingRepository;
    @Autowired
    private EntityManager entityManager;

    private UserAccount user;
    private Beneficiary beneficiary;
    private Scheme scheme;
    private Application application;

    @BeforeEach
    void setUp() {
        Role role = roleRepository.save(new Role(RoleCode.BENEFICIARY, "Beneficiary", "Citizen"));
        user = new UserAccount("testuser", "testuser@example.test", BCrypt_SHAPED_HASH, "Asha Rao");
        user.addRole(role);
        user = userAccountRepository.save(user);

        beneficiary = new Beneficiary("BEN-TEST-0001", "Asha Rao", LocalDate.of(1990, 1, 1));
        beneficiary.setGender(Gender.FEMALE);
        beneficiary.setPhone("9000000099");
        beneficiary.setAddressLine("1 Test Lane");
        beneficiary.setDistrict("Pune");
        beneficiary.setState("Maharashtra");
        beneficiary.setPincode("411001");
        beneficiary.setAnnualIncome(new BigDecimal("150000.00"));
        beneficiary.setCategory(BeneficiaryCategory.OBC);
        beneficiary.setOccupation("Tailor");
        beneficiary.setUserAccount(user);
        beneficiary = beneficiaryRepository.save(beneficiary);

        scheme = new Scheme("SCH-TEST-001", "Test Support Scheme");
        scheme.setDescription("A scheme used by repository tests.");
        scheme.setEligibilityCriteria("Configured rules only.");
        scheme.setBenefitDetails("A test benefit.");
        scheme.setBenefitType(BenefitType.CASH);
        scheme.setDefaultBenefitAmount(new BigDecimal("1000.00"));
        scheme.setAllowsInstallments(true);
        scheme.setMaxInstallments(2);
        scheme.setApplicationOpenFrom(LocalDate.now().minusDays(10));
        scheme.setApplicationOpenTo(LocalDate.now().plusDays(10));
        scheme.setStatus(SchemeStatus.ACTIVE);
        scheme.addEligibilityRule(new SchemeEligibilityRule(RuleField.AGE, RuleOperator.GTE,
                "18", null, "Must be an adult.", 1));
        scheme.addEligibilityRule(new SchemeEligibilityRule(RuleField.ANNUAL_INCOME,
                RuleOperator.LTE, "200000", null, "Income limit.", 2));
        scheme.addRequiredDocument(new SchemeRequiredDocument(DocumentTypeCode.IDENTITY_PROOF,
                "Identity proof", true, 1));
        scheme = schemeRepository.save(scheme);

        application = new Application("APP-TEST-000001", beneficiary, scheme);
        application.setStatus(ApplicationStatus.SUBMITTED);
        application.setSubmittedAt(Instant.now());
        application.setBeneficiarySnapshot("{\"fullName\":\"Asha Rao\"}");
        application = applicationRepository.save(application);

        historyRepository.save(new ApplicationHistory(application, ApplicationStatus.DRAFT,
                ApplicationStatus.SUBMITTED, com.gsbms.domain.enums.ApplicationAction.SUBMITTED,
                "Submitted in test.", user, RoleCode.BENEFICIARY));

        documentRepository.save(new Document(application, DocumentTypeCode.IDENTITY_PROOF,
                "identity.pdf", UUID.randomUUID().toString(), "test/identity.pdf",
                "application/pdf", 128, "a".repeat(64), user));

        Benefit benefit = new Benefit(application, 1, BenefitType.CASH, new BigDecimal("1000.00"),
                LocalDate.now(), user);
        benefit.setPaymentStatus(PaymentStatus.COMPLETED);
        benefitRepository.save(benefit);

        notificationRepository.save(new Notification(user, NotificationType.SYSTEM,
                "Unread one", "First unread message.", null, null));
        notificationRepository.save(new Notification(user, NotificationType.SYSTEM,
                "Unread two", "Second unread message.", null, null));

        auditEventRepository.save(new AuditEvent(user, "testuser", AuditAction.APPLICATION_SUBMITTED,
                "Application", application.getId().toString(), null, "APP-TEST-000001",
                "127.0.0.1", "JUnit"));

        systemSettingRepository.save(new SystemSetting("test.setting", "42",
                SettingValueType.INT, "Setting used by tests."));

        entityManager.flush();
        entityManager.clear();
    }

    @Test
    @DisplayName("Aggregates round-trip and detail queries fetch related entities")
    void aggregatesRoundTrip() {
        UserAccount loaded = userAccountRepository
                .findWithRolesByUsername("TESTUSER").orElseThrow();
        assertThat(loaded.getRoleCodes()).containsExactly(RoleCode.BENEFICIARY);
        assertThat(userAccountRepository.findByEmailIgnoreCase("TESTUSER@EXAMPLE.TEST")).isPresent();

        Beneficiary loadedBeneficiary = beneficiaryRepository
                .findWithAccountById(beneficiary.getId()).orElseThrow();
        assertThat(loadedBeneficiary.getUserAccount().getUsername()).isEqualTo("testuser");
        assertThat(loadedBeneficiary.getRegisteredAt()).isNotNull();

        Scheme loadedScheme = schemeRepository
                .findWithEligibilityRulesById(scheme.getId()).orElseThrow();
        assertThat(loadedScheme.getEligibilityRules()).hasSize(2);
        assertThat(schemeRepository.findWithRequiredDocumentsById(scheme.getId())
                .orElseThrow().getRequiredDocuments()).hasSize(1);
        assertThat(loadedScheme.acceptsApplications(LocalDate.now())).isTrue();

        Application loadedApplication = applicationRepository
                .findDetailById(application.getId()).orElseThrow();
        assertThat(loadedApplication.getBeneficiary().getFullName()).isEqualTo("Asha Rao");
        assertThat(loadedApplication.getScheme().getSchemeCode()).isEqualTo("SCH-TEST-001");
        assertThat(loadedApplication.getBeneficiarySnapshot()).contains("Asha Rao");
    }

    @Test
    @DisplayName("Beneficiary search honours text, district and status filters")
    void beneficiarySearchWorks() {
        Page<Beneficiary> byName = beneficiaryRepository.search("asha", "", null,
                PageRequest.of(0, 10));
        assertThat(byName.getTotalElements()).isEqualTo(1);

        Page<Beneficiary> byDistrict = beneficiaryRepository.search("", "PUNE", null,
                PageRequest.of(0, 10));
        assertThat(byDistrict.getTotalElements()).isEqualTo(1);

        Page<Beneficiary> noMatch = beneficiaryRepository.search("nobody", "", null,
                PageRequest.of(0, 10));
        assertThat(noMatch.getTotalElements()).isZero();
    }

    @Test
    @DisplayName("Application queues, timeline and duplicate guard queries work")
    void applicationQueriesWork() {
        assertThat(applicationRepository.countByStatus(ApplicationStatus.SUBMITTED)).isEqualTo(1);
        assertThat(applicationRepository.findByStatusOrderByCreatedAtDesc(
                ApplicationStatus.SUBMITTED, PageRequest.of(0, 10)).getTotalElements())
                .isEqualTo(1);
        assertThat(applicationRepository.findByStatusInAndAssignedVerifierIsNullOrderByCreatedAtDesc(
                List.of(ApplicationStatus.SUBMITTED), PageRequest.of(0, 10)).getTotalElements())
                .isEqualTo(1);
        assertThat(applicationRepository.countGroupedByStatus())
                .anySatisfy(count -> {
                    assertThat(count.getStatus()).isEqualTo(ApplicationStatus.SUBMITTED);
                    assertThat(count.getTotal()).isEqualTo(1);
                });

        assertThat(historyRepository.findTimeline(application.getId())).hasSize(1);
        assertThat(documentRepository.findMaxVersionNo(application.getId(),
                DocumentTypeCode.IDENTITY_PROOF)).isEqualTo(1);
        assertThat(documentRepository.findByApplicationIdAndCurrentTrueOrderByDocumentTypeCodeAsc(
                application.getId())).hasSize(1);

        boolean liveDuplicate = applicationRepository
                .existsByBeneficiaryIdAndSchemeIdAndStatusIn(beneficiary.getId(), scheme.getId(),
                        List.of(ApplicationStatus.DRAFT, ApplicationStatus.SUBMITTED,
                                ApplicationStatus.UNDER_VERIFICATION));
        assertThat(liveDuplicate).isTrue();

        boolean terminalOnly = applicationRepository
                .existsByBeneficiaryIdAndSchemeIdAndStatusIn(beneficiary.getId(), scheme.getId(),
                        List.of(ApplicationStatus.REJECTED, ApplicationStatus.WITHDRAWN));
        assertThat(terminalOnly).isFalse();
    }

    @Test
    @DisplayName("Benefit totals, notification read state and audit filters work")
    void financialAndNotificationQueriesWork() {
        assertThat(benefitRepository.sumByApplicationIdAndStatus(application.getId(),
                PaymentStatus.COMPLETED)).isEqualByComparingTo("1000.00");
        assertThat(benefitRepository.countByPaymentStatus(PaymentStatus.COMPLETED)).isEqualTo(1);

        assertThat(notificationRepository.countByUserAccountIdAndReadFalse(user.getId())).isEqualTo(2);
        int updated = notificationRepository.markAllRead(user.getId(), Instant.now());
        entityManager.flush();
        entityManager.clear();
        assertThat(updated).isEqualTo(2);
        assertThat(notificationRepository.countByUserAccountIdAndReadFalse(user.getId())).isZero();
        assertThat(notificationRepository.findByUserAccountIdOrderByCreatedAtDesc(user.getId(),
                PageRequest.of(0, 10)).getTotalElements()).isEqualTo(2);

        assertThat(auditEventRepository.findByActionOrderByCreatedAtDesc(
                AuditAction.APPLICATION_SUBMITTED, PageRequest.of(0, 10)).getTotalElements())
                .isEqualTo(1);
        assertThat(auditEventRepository.findByEntityTypeAndEntityIdOrderByCreatedAtDesc(
                "Application", application.getId().toString(), PageRequest.of(0, 10))
                .getTotalElements()).isEqualTo(1);
    }
}