package com.gsbms.service;

import com.gsbms.domain.enums.ApplicationStatus;
import com.gsbms.domain.enums.BeneficiaryCategory;
import com.gsbms.domain.enums.BeneficiaryStatus;
import com.gsbms.domain.enums.EligibilityResult;
import com.gsbms.domain.enums.PaymentStatus;
import com.gsbms.domain.enums.RoleCode;
import com.gsbms.domain.enums.SchemeStatus;
import com.gsbms.dto.common.PageResponse;
import com.gsbms.dto.report.ApplicationReportRow;
import com.gsbms.dto.report.ApplicationStatusCount;
import com.gsbms.dto.report.BeneficiaryReportRow;
import com.gsbms.dto.report.DashboardResponse;
import com.gsbms.dto.report.DashboardSummary;
import com.gsbms.dto.report.DisbursementReportRow;
import com.gsbms.dto.report.DisbursementSummaryRow;
import com.gsbms.dto.report.PersonalDashboard;
import com.gsbms.dto.report.QueueCount;
import com.gsbms.dto.report.SchemeApplicationCount;
import com.gsbms.dto.report.SchemeReportRow;
import com.gsbms.entity.Application;
import com.gsbms.entity.Beneficiary;
import com.gsbms.entity.Benefit;
import com.gsbms.entity.Scheme;
import com.gsbms.exception.ApiException;
import com.gsbms.repository.ApplicationRepository;
import com.gsbms.repository.BeneficiaryRepository;
import com.gsbms.repository.BenefitRepository;
import com.gsbms.repository.NotificationRepository;
import com.gsbms.repository.SchemeRepository;
import com.gsbms.security.AppUserDetails;
import com.gsbms.security.CurrentUser;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Report and dashboard service.
 *
 * <p>Every public method resolves the caller's role and applies its own guard.
 * A controller annotation alone would be insufficient defence in depth, and a
 * beneficiary may never reach organisation-wide figures.</p>
 *
 * <p>All figures are live database aggregates; nothing here is hard-coded.
 * Date filters use the configured business calendar so a report for "today"
 * means the same day as scheme windows and payment checks.</p>
 */
@Service
public class ReportService {

    /** Statuses counted as "in progress" in dashboard cards. */
    private static final Set<ApplicationStatus> PENDING_STATUSES = EnumSet.of(
            ApplicationStatus.SUBMITTED,
            ApplicationStatus.UNDER_VERIFICATION,
            ApplicationStatus.NEEDS_CORRECTION,
            ApplicationStatus.VERIFIED,
            ApplicationStatus.UNDER_REVIEW);

    /** Statuses that represent a positive decision. */
    private static final Set<ApplicationStatus> APPROVED_STATUSES = EnumSet.of(
            ApplicationStatus.APPROVED,
            ApplicationStatus.PENDING_DISBURSEMENT,
            ApplicationStatus.PARTIALLY_DISBURSED,
            ApplicationStatus.DISBURSED);

    private static final Set<ApplicationStatus> DISBURSEMENT_QUEUE = EnumSet.of(
            ApplicationStatus.APPROVED,
            ApplicationStatus.PENDING_DISBURSEMENT,
            ApplicationStatus.PARTIALLY_DISBURSED);

    private static final Set<ApplicationStatus> VERIFIER_QUEUE = EnumSet.of(
            ApplicationStatus.SUBMITTED,
            ApplicationStatus.UNDER_VERIFICATION);

    private static final Set<ApplicationStatus> VERIFIER_ASSIGNED = EnumSet.of(
            ApplicationStatus.SUBMITTED,
            ApplicationStatus.UNDER_VERIFICATION,
            ApplicationStatus.NEEDS_CORRECTION,
            ApplicationStatus.VERIFIED);

    private static final Set<ApplicationStatus> OFFICER_QUEUE = EnumSet.of(
            ApplicationStatus.VERIFIED);

    private static final Set<ApplicationStatus> OFFICER_ASSIGNED = EnumSet.of(
            ApplicationStatus.VERIFIED,
            ApplicationStatus.UNDER_REVIEW,
            ApplicationStatus.NEEDS_CORRECTION);

    private static final Set<RoleCode> GLOBAL_REPORT_ROLES = EnumSet.of(
            RoleCode.ADMINISTRATOR, RoleCode.REPORT_OFFICER);

    private static final Set<RoleCode> APPLICATION_REPORT_ROLES = EnumSet.of(
            RoleCode.ADMINISTRATOR, RoleCode.REPORT_OFFICER, RoleCode.DATA_ENTRY_OPERATOR,
            RoleCode.VERIFIER, RoleCode.SCHEME_OFFICER, RoleCode.DISBURSEMENT_OFFICER);

    private static final Set<RoleCode> DISBURSEMENT_REPORT_ROLES = EnumSet.of(
            RoleCode.ADMINISTRATOR, RoleCode.REPORT_OFFICER, RoleCode.DISBURSEMENT_OFFICER);

    private static final int MAX_PAGE_SIZE = 100;
    private static final int EXPORT_LIMIT = 5000;
    private static final String ALL_SCOPE = "ALL";

    private final ApplicationRepository applicationRepository;
    private final BeneficiaryRepository beneficiaryRepository;
    private final BenefitRepository benefitRepository;
    private final SchemeRepository schemeRepository;
    private final NotificationRepository notificationRepository;
    private final BusinessDate businessDate;
    private final ReportCsvWriter csvWriter;

    public ReportService(ApplicationRepository applicationRepository,
                         BeneficiaryRepository beneficiaryRepository,
                         BenefitRepository benefitRepository,
                         SchemeRepository schemeRepository,
                         NotificationRepository notificationRepository,
                         BusinessDate businessDate,
                         ReportCsvWriter csvWriter) {
        this.applicationRepository = applicationRepository;
        this.beneficiaryRepository = beneficiaryRepository;
        this.benefitRepository = benefitRepository;
        this.schemeRepository = schemeRepository;
        this.notificationRepository = notificationRepository;
        this.businessDate = businessDate;
        this.csvWriter = csvWriter;
    }

    /* ------------------------------------------------------------------ */
    /* Role-shaped dashboard                                               */
    /* ------------------------------------------------------------------ */

    /**
     * Dashboard for the signed-in user. Beneficiaries receive their own claim
     * figures; administrators and report officers receive organisation totals;
     * operational staff receive only the queue counters for their own work.
     */
    @Transactional(readOnly = true)
    public DashboardResponse dashboard() {
        AppUserDetails current = CurrentUser.require();
        RoleCode primaryRole = current.getRoles().stream().findFirst().orElse(null);

        if (current.hasRole(RoleCode.BENEFICIARY)) {
            return new DashboardResponse("BENEFICIARY", RoleCode.BENEFICIARY,
                    businessDate.today(), null, personalDashboard(current), List.of());
        }

        DashboardSummary system = isGlobalReportRole(current) ? systemSummary(current) : null;
        return new DashboardResponse("STAFF", primaryRole, businessDate.today(),
                system, null, dashboardQueues(current));
    }

    private PersonalDashboard personalDashboard(AppUserDetails current) {
        Beneficiary beneficiary = beneficiaryRepository.findByUserAccountId(current.getId())
                .orElse(null);
        if (beneficiary == null) {
            return new PersonalDashboard(0, 0, 0, 0, 0, BigDecimal.ZERO,
                    unreadNotifications(current), businessDate.today());
        }
        Long beneficiaryId = beneficiary.getId();
        long total = applicationRepository.countByBeneficiaryId(beneficiaryId);
        long drafts = applicationRepository.countByBeneficiaryIdAndStatus(
                beneficiaryId, ApplicationStatus.DRAFT);
        long pending = applicationRepository.countByBeneficiaryIdAndStatusIn(
                beneficiaryId, PENDING_STATUSES);
        long approved = applicationRepository.countByBeneficiaryIdAndStatusIn(
                beneficiaryId, APPROVED_STATUSES);
        long rejected = applicationRepository.countByBeneficiaryIdAndStatus(
                beneficiaryId, ApplicationStatus.REJECTED);
        BigDecimal received = benefitRepository.sumByBeneficiaryAndStatus(
                beneficiaryId, PaymentStatus.COMPLETED);
        return new PersonalDashboard(total, pending, approved, rejected, drafts,
                received == null ? BigDecimal.ZERO : received,
                unreadNotifications(current), businessDate.today());
    }

    private List<QueueCount> dashboardQueues(AppUserDetails current) {
        List<QueueCount> queues = new ArrayList<>();
        String applicationLink = "/pages/shared/applications.html";

        if (current.hasRole(RoleCode.VERIFIER)) {
            queues.add(new QueueCount("UNCLAIMED_VERIFICATION", "Unclaimed submissions",
                    applicationRepository.countByStatusInAndAssignedVerifierIsNull(VERIFIER_QUEUE),
                    applicationLink + "?status=SUBMITTED"));
            queues.add(new QueueCount("MY_VERIFICATION", "Assigned to me",
                    applicationRepository.countByAssignedVerifierIdAndStatusIn(
                            current.getId(), VERIFIER_ASSIGNED),
                    applicationLink + "?status=UNDER_VERIFICATION"));
        }
        if (current.hasRole(RoleCode.SCHEME_OFFICER)) {
            queues.add(new QueueCount("UNCLAIMED_REVIEW", "Verified, awaiting review",
                    applicationRepository.countByStatusInAndAssignedOfficerIsNull(OFFICER_QUEUE),
                    applicationLink + "?status=VERIFIED"));
            queues.add(new QueueCount("MY_REVIEW", "My review cases",
                    applicationRepository.countByAssignedOfficerIdAndStatusIn(
                            current.getId(), OFFICER_ASSIGNED),
                    applicationLink + "?status=UNDER_REVIEW"));
        }
        if (current.hasRole(RoleCode.DISBURSEMENT_OFFICER)) {
            queues.add(new QueueCount("AWAITING_DISBURSEMENT", "Approved, awaiting payment",
                    applicationRepository.countByStatusIn(DISBURSEMENT_QUEUE),
                    applicationLink + "?status=PENDING_DISBURSEMENT"));
            queues.add(new QueueCount("PARTIAL_DISBURSEMENT", "Partially disbursed",
                    applicationRepository.countByStatus(ApplicationStatus.PARTIALLY_DISBURSED),
                    applicationLink + "?status=PARTIALLY_DISBURSED"));
            queues.add(new QueueCount("COMPLETED_DISBURSEMENT", "Fully disbursed",
                    applicationRepository.countByStatus(ApplicationStatus.DISBURSED),
                    applicationLink + "?status=DISBURSED"));
        }
        if (current.hasRole(RoleCode.DATA_ENTRY_OPERATOR)) {
            queues.add(new QueueCount("DRAFTS", "Draft applications",
                    applicationRepository.countByStatus(ApplicationStatus.DRAFT),
                    applicationLink + "?status=DRAFT"));
            queues.add(new QueueCount("SUBMITTED", "Submitted applications",
                    applicationRepository.countByStatus(ApplicationStatus.SUBMITTED),
                    applicationLink + "?status=SUBMITTED"));
            queues.add(new QueueCount("BENEFICIARIES", "Beneficiary records",
                    beneficiaryRepository.count(),
                    "/pages/shared/beneficiaries.html"));
            queues.add(new QueueCount("ACTIVE_SCHEMES", "Active schemes",
                    schemeRepository.countByStatus(SchemeStatus.ACTIVE),
                    "/pages/shared/schemes.html"));
        }
        if (current.hasRole(RoleCode.ADMINISTRATOR)) {
            queues.add(new QueueCount("PENDING_APPLICATIONS", "Applications in progress",
                    applicationRepository.countByStatusIn(PENDING_STATUSES), applicationLink));
            queues.add(new QueueCount("NEEDS_CORRECTION", "Awaiting citizen correction",
                    applicationRepository.countByStatus(ApplicationStatus.NEEDS_CORRECTION),
                    applicationLink + "?status=NEEDS_CORRECTION"));
            queues.add(new QueueCount("PENDING_DISBURSEMENT", "Pending disbursement",
                    applicationRepository.countByStatusIn(DISBURSEMENT_QUEUE), applicationLink));
        }
        return queues;
    }

    /* ------------------------------------------------------------------ */
    /* Global summary (administrator and report officer)                   */
    /* ------------------------------------------------------------------ */

    private DashboardSummary systemSummary(AppUserDetails current) {
        long totalBeneficiaries = beneficiaryRepository.count();
        long activeBeneficiaries = beneficiaryRepository.countByStatus(BeneficiaryStatus.ACTIVE);
        long totalSchemes = schemeRepository.count();
        long activeSchemes = schemeRepository.countByStatus(SchemeStatus.ACTIVE);

        Map<ApplicationStatus, Long> counts = applicationRepository.countGroupedByStatus()
                .stream()
                .collect(Collectors.toMap(
                        ApplicationRepository.StatusCount::getStatus,
                        ApplicationRepository.StatusCount::getTotal));

        long totalApplications = counts.values().stream().mapToLong(Long::longValue).sum();
        long pendingApplications = PENDING_STATUSES.stream()
                .mapToLong(status -> counts.getOrDefault(status, 0L))
                .sum();
        long approvedApplications = APPROVED_STATUSES.stream()
                .mapToLong(status -> counts.getOrDefault(status, 0L))
                .sum();
        long rejectedApplications = counts.getOrDefault(ApplicationStatus.REJECTED, 0L);

        long pendingDisbursements = benefitRepository.countByPaymentStatus(PaymentStatus.PENDING)
                + benefitRepository.countByPaymentStatus(PaymentStatus.PARTIAL);
        long completedDisbursements = benefitRepository.countByPaymentStatus(PaymentStatus.COMPLETED);

        BigDecimal totalDisbursed = benefitRepository.sumByStatusBetween(
                PaymentStatus.COMPLETED,
                LocalDate.of(2000, 1, 1),
                businessDate.today().plusDays(1));

        return new DashboardSummary(
                totalBeneficiaries,
                activeBeneficiaries,
                totalSchemes,
                activeSchemes,
                totalApplications,
                pendingApplications,
                approvedApplications,
                rejectedApplications,
                pendingDisbursements,
                completedDisbursements,
                unreadNotifications(current),
                totalDisbursed == null ? BigDecimal.ZERO : totalDisbursed,
                businessDate.today());
    }

    /* ------------------------------------------------------------------ */
    /* Aggregates for report charts                                        */
    /* ------------------------------------------------------------------ */

    /** Application counts broken down by lifecycle status. */
    @Transactional(readOnly = true)
    public List<ApplicationStatusCount> applicationsByStatus() {
        requireGlobalReportAccess(CurrentUser.require());
        return applicationRepository.countGroupedByStatus()
                .stream()
                .map(row -> new ApplicationStatusCount(row.getStatus(), row.getTotal()))
                .toList();
    }

    /** Application counts per scheme and status. */
    @Transactional(readOnly = true)
    public List<SchemeApplicationCount> applicationsByScheme() {
        requireGlobalReportAccess(CurrentUser.require());
        return applicationRepository.countGroupedBySchemeAndStatus()
                .stream()
                .map(row -> new SchemeApplicationCount(
                        row.getSchemeId(), row.getSchemeName(), row.getStatus(), row.getTotal()))
                .toList();
    }

    /** Disbursement summary grouped by payment status. */
    @Transactional(readOnly = true)
    public List<DisbursementSummaryRow> disbursementSummary() {
        requireAnyRole(CurrentUser.require(), DISBURSEMENT_REPORT_ROLES);
        return benefitRepository.countGroupedByStatus()
                .stream()
                .map(row -> new DisbursementSummaryRow(
                        row.getPaymentStatus(), row.getTotal(), row.getTotalAmount()))
                .toList();
    }

    /* ------------------------------------------------------------------ */
    /* Registers                                                           */
    /* ------------------------------------------------------------------ */

    /** Paged application register, scoped to the caller's role. */
    @Transactional(readOnly = true)
    public PageResponse<ApplicationReportRow> applicationReport(String search,
                                                                 ApplicationStatus status,
                                                                 Long schemeId,
                                                                 EligibilityResult eligibility,
                                                                 LocalDate from,
                                                                 LocalDate to,
                                                                 int page,
                                                                 int size) {
        AppUserDetails current = CurrentUser.require();
        requireAnyRole(current, APPLICATION_REPORT_ROLES);
        validateRange(from, to);

        Pageable pageable = PageRequest.of(Math.max(page, 0), clampSize(size));
        Page<Application> result = applicationRepository.searchReport(
                normalize(search), status, schemeId, eligibility,
                businessDate.startOfDay(from), businessDate.startOfNextDay(to),
                applicationScope(current), current.getId(),
                VERIFIER_QUEUE, OFFICER_QUEUE, DISBURSEMENT_QUEUE, pageable);
        return PageResponse.from(result, this::toApplicationRow);
    }

    /** Paged beneficiary register. Restricted to report roles. */
    @Transactional(readOnly = true)
    public PageResponse<BeneficiaryReportRow> beneficiaryReport(String search,
                                                                 String district,
                                                                 BeneficiaryCategory category,
                                                                 BeneficiaryStatus status,
                                                                 LocalDate from,
                                                                 LocalDate to,
                                                                 int page,
                                                                 int size) {
        requireGlobalReportAccess(CurrentUser.require());
        validateRange(from, to);

        Pageable pageable = PageRequest.of(Math.max(page, 0), clampSize(size));
        Page<Beneficiary> result = beneficiaryRepository.searchReport(
                normalize(search), normalize(district), category, status,
                businessDate.startOfDay(from), businessDate.startOfNextDay(to), pageable);
        return PageResponse.from(result, this::toBeneficiaryRow);
    }

    /** Scheme performance rows. Restricted to report roles. */
    @Transactional(readOnly = true)
    public List<SchemeReportRow> schemeReport(SchemeStatus status, LocalDate from, LocalDate to) {
        requireGlobalReportAccess(CurrentUser.require());
        validateRange(from, to);
        return buildSchemeReport(status, from, to);
    }

    /** Paged disbursement register. */
    @Transactional(readOnly = true)
    public PageResponse<DisbursementReportRow> disbursementReport(PaymentStatus status,
                                                                   Long schemeId,
                                                                   LocalDate from,
                                                                   LocalDate to,
                                                                   int page,
                                                                   int size) {
        requireAnyRole(CurrentUser.require(), DISBURSEMENT_REPORT_ROLES);
        validateRange(from, to);

        Pageable pageable = PageRequest.of(Math.max(page, 0), clampSize(size));
        Page<Benefit> result = benefitRepository.searchReport(status, schemeId, from, to, pageable);
        return PageResponse.from(result, this::toDisbursementRow);
    }

    private List<SchemeReportRow> buildSchemeReport(SchemeStatus status, LocalDate from,
                                                    LocalDate to) {
        Map<Long, ApplicationRepository.SchemeTotals> applicationTotals =
                applicationRepository.schemeTotals(APPROVED_STATUSES, ApplicationStatus.DISBURSED,
                                businessDate.startOfDay(from), businessDate.startOfNextDay(to))
                        .stream()
                        .collect(Collectors.toMap(
                                ApplicationRepository.SchemeTotals::getSchemeId, row -> row));
        Map<Long, BenefitRepository.SchemeBenefitTotals> benefitTotals =
                benefitRepository.schemeBenefitTotals(PaymentStatus.COMPLETED, from, to)
                        .stream()
                        .collect(Collectors.toMap(
                                BenefitRepository.SchemeBenefitTotals::getSchemeId, row -> row));

        return schemeRepository.findAll(Sort.by(Sort.Direction.ASC, "name")).stream()
                .filter(scheme -> status == null || scheme.getStatus() == status)
                .map(scheme -> {
                    ApplicationRepository.SchemeTotals counts = applicationTotals.get(scheme.getId());
                    BenefitRepository.SchemeBenefitTotals money = benefitTotals.get(scheme.getId());
                    return new SchemeReportRow(
                            scheme.getId(),
                            scheme.getSchemeCode(),
                            scheme.getName(),
                            scheme.getStatus(),
                            scheme.getBenefitType(),
                            counts == null ? 0 : counts.getTotal(),
                            counts == null || counts.getApproved() == null ? 0 : counts.getApproved(),
                            counts == null || counts.getDisbursed() == null ? 0 : counts.getDisbursed(),
                            money == null || money.getDisbursedAmount() == null
                                    ? BigDecimal.ZERO : money.getDisbursedAmount());
                })
                .toList();
    }

    /* ------------------------------------------------------------------ */
    /* CSV exports                                                         */
    /* ------------------------------------------------------------------ */

    /**
     * CSV export of the application register. Exports are limited to report
     * roles by the approved permission matrix. At most {@value #EXPORT_LIMIT}
     * rows are written in one download to bound memory and response size.
     */
    @Transactional(readOnly = true)
    public byte[] exportApplications(String search, ApplicationStatus status, Long schemeId,
                                     EligibilityResult eligibility, LocalDate from, LocalDate to) {
        AppUserDetails current = CurrentUser.require();
        requireGlobalReportAccess(current);
        validateRange(from, to);

        Pageable pageable = PageRequest.of(0, EXPORT_LIMIT);
        List<Application> rows = applicationRepository.searchReport(
                normalize(search), status, schemeId, eligibility,
                businessDate.startOfDay(from), businessDate.startOfNextDay(to),
                ALL_SCOPE, current.getId(),
                VERIFIER_QUEUE, OFFICER_QUEUE, DISBURSEMENT_QUEUE, pageable).getContent();

        List<List<String>> data = rows.stream().map(row -> List.of(
                text(row.getApplicationNo()),
                text(row.getBeneficiary().getBeneficiaryCode()),
                text(row.getBeneficiary().getFullName()),
                text(row.getScheme().getSchemeCode()),
                text(row.getScheme().getName()),
                text(row.getStatus()),
                text(row.getEligibilityResult()),
                text(row.getSubmittedAt()),
                text(row.getDecisionRemarks()))).toList();

        return csvWriter.write(List.of("Application No", "Beneficiary Code", "Beneficiary",
                "Scheme Code", "Scheme", "Status", "Eligibility", "Submitted At",
                "Decision Remarks"), data);
    }

    /** CSV export of the beneficiary register. */
    @Transactional(readOnly = true)
    public byte[] exportBeneficiaries(String search, String district,
                                      BeneficiaryCategory category, BeneficiaryStatus status,
                                      LocalDate from, LocalDate to) {
        requireGlobalReportAccess(CurrentUser.require());
        validateRange(from, to);

        Pageable pageable = PageRequest.of(0, EXPORT_LIMIT);
        List<Beneficiary> rows = beneficiaryRepository.searchReport(
                normalize(search), normalize(district), category, status,
                businessDate.startOfDay(from), businessDate.startOfNextDay(to), pageable)
                .getContent();

        List<List<String>> data = rows.stream().map(row -> List.of(
                text(row.getBeneficiaryCode()),
                text(row.getFullName()),
                text(row.getDistrict()),
                text(row.getState()),
                text(row.getCategory()),
                text(row.getStatus()),
                text(row.getAnnualIncome()),
                text(row.getRegisteredAt()))).toList();

        return csvWriter.write(List.of("Beneficiary Code", "Full Name", "District", "State",
                "Category", "Status", "Annual Income", "Registered At"), data);
    }

    /** CSV export of scheme performance. */
    @Transactional(readOnly = true)
    public byte[] exportSchemes(SchemeStatus status, LocalDate from, LocalDate to) {
        requireGlobalReportAccess(CurrentUser.require());
        validateRange(from, to);

        List<List<String>> data = buildSchemeReport(status, from, to).stream()
                .map(row -> List.of(
                        text(row.schemeCode()),
                        text(row.schemeName()),
                        text(row.status()),
                        text(row.benefitType()),
                        text(row.totalApplications()),
                        text(row.approvedApplications()),
                        text(row.disbursedApplications()),
                        text(row.disbursedAmount())))
                .toList();

        return csvWriter.write(List.of("Scheme Code", "Scheme Name", "Status", "Benefit Type",
                "Total Applications", "Approved", "Fully Disbursed", "Disbursed Amount"), data);
    }

    /** CSV export of the disbursement register. */
    @Transactional(readOnly = true)
    public byte[] exportDisbursements(PaymentStatus status, Long schemeId,
                                      LocalDate from, LocalDate to) {
        requireGlobalReportAccess(CurrentUser.require());
        validateRange(from, to);

        Pageable pageable = PageRequest.of(0, EXPORT_LIMIT);
        List<Benefit> rows = benefitRepository.searchReport(status, schemeId, from, to, pageable)
                .getContent();

        List<List<String>> data = rows.stream().map(row -> List.of(
                text(row.getApplication().getApplicationNo()),
                text(row.getApplication().getBeneficiary().getBeneficiaryCode()),
                text(row.getApplication().getBeneficiary().getFullName()),
                text(row.getApplication().getScheme().getName()),
                text(row.getInstallmentNo()),
                text(row.getBenefitType()),
                text(row.getAmount()),
                text(row.getDisbursementDate()),
                text(row.getPaymentStatus()),
                text(row.getPaymentReference()),
                text(row.getRecordedBy().getFullName()))).toList();

        return csvWriter.write(List.of("Application No", "Beneficiary Code", "Beneficiary",
                "Scheme", "Instalment", "Type", "Amount", "Date", "Payment Status",
                "Reference", "Recorded By"), data);
    }

    /* ------------------------------------------------------------------ */
    /* Mapping                                                             */
    /* ------------------------------------------------------------------ */

    private ApplicationReportRow toApplicationRow(Application application) {
        return new ApplicationReportRow(
                application.getId(),
                application.getApplicationNo(),
                application.getBeneficiary().getBeneficiaryCode(),
                application.getBeneficiary().getFullName(),
                application.getScheme().getSchemeCode(),
                application.getScheme().getName(),
                application.getStatus(),
                application.getEligibilityResult(),
                nameOf(application.getAssignedVerifier()),
                nameOf(application.getAssignedOfficer()),
                application.getDecisionRemarks(),
                application.getSubmittedAt(),
                application.getCreatedAt());
    }

    private BeneficiaryReportRow toBeneficiaryRow(Beneficiary beneficiary) {
        return new BeneficiaryReportRow(
                beneficiary.getId(),
                beneficiary.getBeneficiaryCode(),
                beneficiary.getFullName(),
                beneficiary.getDistrict(),
                beneficiary.getState(),
                beneficiary.getCategory(),
                beneficiary.getStatus(),
                beneficiary.getAnnualIncome(),
                beneficiary.getRegisteredAt());
    }

    private DisbursementReportRow toDisbursementRow(Benefit benefit) {
        Application application = benefit.getApplication();
        return new DisbursementReportRow(
                benefit.getId(),
                application.getApplicationNo(),
                application.getBeneficiary().getBeneficiaryCode(),
                application.getBeneficiary().getFullName(),
                application.getScheme().getName(),
                benefit.getInstallmentNo(),
                benefit.getBenefitType(),
                benefit.getAmount(),
                benefit.getDisbursementDate(),
                benefit.getPaymentStatus(),
                benefit.getPaymentReference(),
                nameOf(benefit.getRecordedBy()));
    }

    private static String nameOf(com.gsbms.entity.UserAccount account) {
        return account == null ? null : account.getFullName();
    }

    /* ------------------------------------------------------------------ */
    /* Guards and helpers                                                  */
    /* ------------------------------------------------------------------ */

    private static boolean isGlobalReportRole(AppUserDetails current) {
        return GLOBAL_REPORT_ROLES.stream().anyMatch(current::hasRole);
    }

    private static void requireGlobalReportAccess(AppUserDetails current) {
        if (!isGlobalReportRole(current)) {
            throw forbidden();
        }
    }

    private static void requireAnyRole(AppUserDetails current, Set<RoleCode> allowed) {
        if (allowed.stream().noneMatch(current::hasRole)) {
            throw forbidden();
        }
    }

    private static ApiException forbidden() {
        return new ApiException(HttpStatus.FORBIDDEN, "REPORT_FORBIDDEN",
                "Your role does not permit access to this report.");
    }

    /**
     * Role scope for the application register:
     * administrators, report officers and data-entry operators see every row;
     * verifiers and officers see their own work plus unclaimed queue items;
     * disbursement officers see only approved and later states.
     */
    private static String applicationScope(AppUserDetails current) {
        if (current.hasRole(RoleCode.ADMINISTRATOR)
                || current.hasRole(RoleCode.REPORT_OFFICER)
                || current.hasRole(RoleCode.DATA_ENTRY_OPERATOR)) {
            return ALL_SCOPE;
        }
        if (current.hasRole(RoleCode.VERIFIER)) {
            return "VERIFIER";
        }
        if (current.hasRole(RoleCode.SCHEME_OFFICER)) {
            return "OFFICER";
        }
        if (current.hasRole(RoleCode.DISBURSEMENT_OFFICER)) {
            return "DISBURSEMENT";
        }
        return ALL_SCOPE;
    }

    private static int clampSize(int size) {
        return Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim();
    }

    private static String text(Object value) {
        return ReportCsvWriter.text(value);
    }

    private void validateRange(LocalDate from, LocalDate to) {
        if (from != null && to != null && from.isAfter(to)) {
            throw ApiException.badRequest("INVALID_REPORT_RANGE",
                    "The report start date must not be after the end date.");
        }
    }

    private long unreadNotifications(AppUserDetails current) {
        return notificationRepository.countByUserAccountIdAndReadFalse(current.getId());
    }
}
