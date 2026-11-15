package com.gsbms.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.gsbms.domain.enums.ApplicationStatus;
import com.gsbms.domain.enums.PaymentStatus;
import com.gsbms.domain.enums.RoleCode;
import com.gsbms.domain.enums.SchemeStatus;
import com.gsbms.entity.Application;
import com.gsbms.entity.Beneficiary;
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
import com.gsbms.repository.SchemeRequiredDocumentRepository;
import com.gsbms.repository.SchemeEligibilityRuleRepository;
import com.gsbms.repository.SystemSettingRepository;
import com.gsbms.repository.UserAccountRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;

/**
 * Verifies that the development seed loads a coherent, complete demonstration
 * data set: every role, every application state, working credentials and
 * referentially consistent rules, documents, timelines and disbursements.
 */
@SpringBootTest(properties = {
        "app.seed-demo-data=true",
        "app.upload-dir=target/test-uploads",
        "spring.datasource.url=jdbc:h2:mem:gsbms_seed;MODE=MySQL;"
                + "DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1"
})
@ActiveProfiles("test")
class DemoDataSeederTest {

    @Autowired
    private DemoDataSeeder seeder;
    @Autowired
    private RoleRepository roleRepository;
    @Autowired
    private UserAccountRepository userAccountRepository;
    @Autowired
    private BeneficiaryRepository beneficiaryRepository;
    @Autowired
    private SchemeRepository schemeRepository;
    @Autowired
    private SchemeEligibilityRuleRepository ruleRepository;
    @Autowired
    private SchemeRequiredDocumentRepository requiredDocumentRepository;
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
    private PasswordEncoder passwordEncoder;

    @Test
    @DisplayName("Seed creates the expected volumes and covers every application state")
    void seedVolumesAndStateCoverage() {
        assertThat(roleRepository.count()).isEqualTo(7);
        assertThat(userAccountRepository.count()).isEqualTo(8);
        assertThat(beneficiaryRepository.count()).isEqualTo(10);
        assertThat(schemeRepository.count()).isEqualTo(6);
        assertThat(applicationRepository.count()).isEqualTo(14);

        List<Application> applications = applicationRepository.findAll();
        assertThat(applications).extracting(Application::getStatus)
                .containsExactlyInAnyOrderElementsOf(EnumSet.allOf(ApplicationStatus.class));

        assertThat(schemeRepository.countByStatus(SchemeStatus.ACTIVE)).isEqualTo(5);
        assertThat(schemeRepository.countByStatus(SchemeStatus.INACTIVE)).isEqualTo(1);
        assertThat(beneficiaryRepository.count()).isEqualTo(10);
        assertThat(notificationRepository.count()).isEqualTo(14);
        assertThat(auditEventRepository.count()).isEqualTo(15);
        assertThat(systemSettingRepository.count()).isEqualTo(11);
        assertThat(systemSettingRepository.findById("auth.self-registration-enabled")
                .orElseThrow().getSettingValue()).isEqualTo("true");
        assertThat(systemSettingRepository
                .findById("applications.eligibility-blocking-enabled")
                .orElseThrow().getSettingValue()).isEqualTo("true");
    }

    @Test
    @DisplayName("Staff and beneficiary credentials are usable and roles are assigned")
    void credentialsAndRoles() {
        UserAccount admin = userAccountRepository.findWithRolesByUsername("admin").orElseThrow();
        assertThat(admin.getRoleCodes()).containsExactly(RoleCode.ADMINISTRATOR);
        assertThat(passwordEncoder.matches("Admin@2026", admin.getPasswordHash())).isTrue();
        assertThat(admin.getPasswordHash()).startsWith("$2a$12$");

        UserAccount applicant = userAccountRepository
                .findWithRolesByUsername("beneficiary1").orElseThrow();
        assertThat(applicant.getRoleCodes()).containsExactly(RoleCode.BENEFICIARY);
        assertThat(passwordEncoder.matches("Beneficiary@2026", applicant.getPasswordHash())).isTrue();

        Beneficiary linked = beneficiaryRepository.findByUserAccountId(applicant.getId())
                .orElseThrow();
        assertThat(linked.getFullName()).isEqualTo("Ananya Krishnan");
    }

    @Test
    @DisplayName("Every scheme has configuration; closed schemes reject applications")
    void schemeConfigurationIsComplete() {
        for (Scheme scheme : schemeRepository.findAll()) {
            assertThat(ruleRepository.countBySchemeIdAndActiveTrue(scheme.getId()))
                    .as("active rules for %s", scheme.getSchemeCode())
                    .isPositive();
            assertThat(requiredDocumentRepository.countBySchemeId(scheme.getId()))
                    .as("required documents for %s", scheme.getSchemeCode())
                    .isPositive();
        }

        Scheme closed = schemeRepository.findBySchemeCode("SCH-2026-006").orElseThrow();
        assertThat(closed.getStatus()).isEqualTo(SchemeStatus.INACTIVE);
        assertThat(closed.acceptsApplications(LocalDate.now())).isFalse();

        Scheme open = schemeRepository.findBySchemeCode("SCH-2026-001").orElseThrow();
        assertThat(open.acceptsApplications(LocalDate.now())).isTrue();
    }

    @Test
    @DisplayName("Applications carry snapshots, timelines and required documents")
    void applicationsAreCoherent() {
        for (Application application : applicationRepository.findAll()) {
            assertThat(application.getBeneficiarySnapshot())
                    .as("snapshot for %s", application.getApplicationNo())
                    .isNotBlank();
            assertThat(historyRepository.findTimeline(application.getId()))
                    .as("timeline for %s", application.getApplicationNo())
                    .isNotEmpty();

            long currentDocuments = documentRepository
                    .countByApplicationIdAndCurrentTrue(application.getId());
            if (application.getStatus() == ApplicationStatus.DRAFT
                    || application.getStatus() == ApplicationStatus.CANCELLED
                    || application.getStatus() == ApplicationStatus.WITHDRAWN) {
                assertThat(currentDocuments).isZero();
            } else {
                assertThat(currentDocuments)
                        .as("current documents for %s", application.getApplicationNo())
                        .isPositive();
            }
        }
    }

    @Test
    @DisplayName("Disbursements reconcile with application decisions")
    void disbursementsReconcile() {
        Application disbursed = applicationRepository.findByApplicationNo("APP-2026-000001")
                .orElseThrow();
        assertThat(benefitRepository.findByApplicationIdOrderByInstallmentNoAsc(disbursed.getId()))
                .hasSize(2);
        assertThat(benefitRepository.sumByApplicationIdAndStatus(disbursed.getId(),
                PaymentStatus.COMPLETED)).isEqualByComparingTo(new BigDecimal("25000.00"));

        Application partial = applicationRepository.findByApplicationNo("APP-2026-000013")
                .orElseThrow();
        assertThat(benefitRepository.sumByApplicationIdAndStatus(partial.getId(),
                PaymentStatus.COMPLETED)).isEqualByComparingTo(new BigDecimal("12500.00"));
        assertThat(benefitRepository.findByApplicationIdOrderByInstallmentNoAsc(partial.getId()))
                .anySatisfy(benefit -> assertThat(benefit.getPaymentStatus())
                        .isEqualTo(PaymentStatus.PENDING));

        assertThat(notificationRepository.countByUserAccountIdAndReadFalse(
                userAccountRepository.findByUsernameIgnoreCase("verifier").orElseThrow().getId()))
                .isPositive();
    }

    @Test
    @DisplayName("Running the seeder again leaves the data set untouched")
    void seederIsIdempotent() {
        long users = userAccountRepository.count();
        long applications = applicationRepository.count();
        long documents = documentRepository.count();

        seeder.run(new DefaultApplicationArguments(new String[0]));

        assertThat(userAccountRepository.count()).isEqualTo(users);
        assertThat(applicationRepository.count()).isEqualTo(applications);
        assertThat(documentRepository.count()).isEqualTo(documents);
    }
}