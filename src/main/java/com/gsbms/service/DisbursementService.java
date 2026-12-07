package com.gsbms.service;

import com.gsbms.domain.enums.ApplicationAction;
import com.gsbms.domain.enums.ApplicationStatus;
import com.gsbms.domain.enums.AuditAction;
import com.gsbms.domain.enums.BenefitType;
import com.gsbms.domain.enums.NotificationType;
import com.gsbms.domain.enums.PaymentStatus;
import com.gsbms.domain.enums.RoleCode;
import com.gsbms.dto.disbursement.DisbursementResponse;
import com.gsbms.dto.disbursement.DisbursementSummaryResponse;
import com.gsbms.dto.disbursement.RecordDisbursementRequest;
import com.gsbms.dto.disbursement.UpdateDisbursementRequest;
import com.gsbms.entity.Application;
import com.gsbms.entity.ApplicationHistory;
import com.gsbms.entity.Benefit;
import com.gsbms.entity.Scheme;
import com.gsbms.entity.UserAccount;
import com.gsbms.exception.ApiException;
import com.gsbms.repository.ApplicationHistoryRepository;
import com.gsbms.repository.ApplicationRepository;
import com.gsbms.repository.BenefitRepository;
import com.gsbms.repository.UserAccountRepository;
import com.gsbms.security.AppUserDetails;
import com.gsbms.security.CurrentUser;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Benefit disbursement: recording and correcting instalments against approved
 * applications, and keeping the application lifecycle in step.
 *
 * <p>The approved design fixes the entitlement per scheme
 * ({@code schemes.default_benefit_amount}) and treats disbursement as an
 * administrative record rather than a payment-gateway transfer. The service
 * derives the next instalment number and all totals from persisted rows; it
 * never accepts an application status or an instalment number from the
 * client.</p>
 */
@Service
public class DisbursementService {

    private static final String ADVISORY_NOTE =
            "Disbursements are administrative records in this academic prototype. "
                    + "No payment gateway, bank transfer or official government payment is performed.";

    /**
     * States that may accept a new disbursement. {@code APPROVED} is retained
     * for historical seed rows; normal approvals move straight to
     * {@code PENDING_DISBURSEMENT}.
     */
    private static final Set<ApplicationStatus> DISBURSABLE_STATUSES = EnumSet.of(
            ApplicationStatus.APPROVED,
            ApplicationStatus.PENDING_DISBURSEMENT,
            ApplicationStatus.PARTIALLY_DISBURSED);

    /** States in which an existing instalment may be corrected. */
    private static final Set<ApplicationStatus> UPDATABLE_STATUSES = EnumSet.of(
            ApplicationStatus.APPROVED,
            ApplicationStatus.PENDING_DISBURSEMENT,
            ApplicationStatus.PARTIALLY_DISBURSED,
            ApplicationStatus.DISBURSED);

    /** States whose disbursement history is visible to disbursement staff. */
    private static final Set<ApplicationStatus> VIEWABLE_STATUSES = EnumSet.of(
            ApplicationStatus.APPROVED,
            ApplicationStatus.PENDING_DISBURSEMENT,
            ApplicationStatus.PARTIALLY_DISBURSED,
            ApplicationStatus.DISBURSED,
            ApplicationStatus.CLOSED);

    private static final BigDecimal ZERO = BigDecimal.ZERO;

    private final ApplicationRepository applicationRepository;
    private final ApplicationHistoryRepository historyRepository;
    private final BenefitRepository benefitRepository;
    private final UserAccountRepository userAccountRepository;
    private final AuditService auditService;
    private final NotificationService notificationService;
    private final BusinessDate businessDate;

    public DisbursementService(ApplicationRepository applicationRepository,
                               ApplicationHistoryRepository historyRepository,
                               BenefitRepository benefitRepository,
                               UserAccountRepository userAccountRepository,
                               AuditService auditService,
                               NotificationService notificationService,
                               BusinessDate businessDate) {
        this.applicationRepository = applicationRepository;
        this.historyRepository = historyRepository;
        this.benefitRepository = benefitRepository;
        this.userAccountRepository = userAccountRepository;
        this.auditService = auditService;
        this.notificationService = notificationService;
        this.businessDate = businessDate;
    }

    /* ------------------------------------------------------------------ */
    /* Reads                                                              */
    /* ------------------------------------------------------------------ */

    @Transactional(readOnly = true)
    public List<DisbursementResponse> list(Long applicationId) {
        AppUserDetails current = CurrentUser.require();
        Application application = findApplication(applicationId);
        ensureCanView(application, current);
        return benefitRepository.findByApplicationIdOrderByInstallmentNoAsc(applicationId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    /**
     * Builds the aggregate panel for an application detail response. Visibility
     * is decided by {@link #canView(Application, AppUserDetails)} before this
     * method is called.
     */
    public DisbursementSummaryResponse summaryFor(Application application) {
        List<Benefit> benefits = benefitRepository
                .findByApplicationIdOrderByInstallmentNoAsc(application.getId());
        Scheme scheme = application.getScheme();
        BigDecimal entitlement = scheme.getDefaultBenefitAmount();
        boolean configured = entitlement != null && entitlement.compareTo(ZERO) > 0;

        BigDecimal scheduled = ZERO;
        BigDecimal completed = ZERO;
        BigDecimal partial = ZERO;
        BigDecimal pending = ZERO;
        BigDecimal failed = ZERO;
        for (Benefit benefit : benefits) {
            BigDecimal amount = benefit.getAmount();
            switch (benefit.getPaymentStatus()) {
                case COMPLETED -> completed = completed.add(amount);
                case PARTIAL -> partial = partial.add(amount);
                case PENDING -> pending = pending.add(amount);
                case FAILED -> failed = failed.add(amount);
            }
            if (benefit.getPaymentStatus() != PaymentStatus.FAILED) {
                scheduled = scheduled.add(amount);
            }
        }

        int maxInstallments = maxInstallments(scheme);
        int nextInstallmentNo = benefits.stream()
                .mapToInt(Benefit::getInstallmentNo)
                .max()
                .orElse(0) + 1;
        boolean fullyDisbursed = configured && completed.compareTo(entitlement) >= 0;
        boolean canRecord = DISBURSABLE_STATUSES.contains(application.getStatus())
                && configured
                && benefits.size() < maxInstallments
                && scheduled.compareTo(entitlement) < 0;

        return new DisbursementSummaryResponse(
                application.getId(),
                configured,
                entitlement,
                scheduled,
                completed,
                partial,
                pending,
                failed,
                configured ? nonNegative(entitlement.subtract(completed)) : null,
                configured ? nonNegative(entitlement.subtract(scheduled)) : null,
                scheme.isAllowsInstallments(),
                maxInstallments,
                benefits.size(),
                nextInstallmentNo,
                canRecord,
                fullyDisbursed,
                ADVISORY_NOTE,
                benefits.stream().map(this::toResponse).toList());
    }

    /** Whether the caller may see this application's disbursement history. */
    public boolean canView(Application application, AppUserDetails current) {
        if (hasAnyRole(current, RoleCode.ADMINISTRATOR, RoleCode.REPORT_OFFICER)) {
            return true;
        }
        if (current.hasRole(RoleCode.BENEFICIARY) && isBeneficiaryOwner(application, current)) {
            return true;
        }
        if (current.hasRole(RoleCode.DISBURSEMENT_OFFICER)
                && VIEWABLE_STATUSES.contains(application.getStatus())) {
            return true;
        }
        return current.hasRole(RoleCode.SCHEME_OFFICER)
                && application.getAssignedOfficer() != null
                && application.getAssignedOfficer().getId().equals(current.getId());
    }

    /* ------------------------------------------------------------------ */
    /* Writes                                                             */
    /* ------------------------------------------------------------------ */

    @Transactional
    public DisbursementResponse record(Long applicationId, RecordDisbursementRequest request) {
        AppUserDetails current = requireDisbursementOfficer();
        Application application = findForUpdate(applicationId);
        requireDisbursable(application, "record a disbursement");

        Scheme scheme = application.getScheme();
        BigDecimal entitlement = requireEntitlement(scheme);
        List<Benefit> benefits = new ArrayList<>(benefitRepository
                .findByApplicationIdOrderByInstallmentNoAsc(applicationId));
        int maxInstallments = maxInstallments(scheme);
        if (benefits.size() >= maxInstallments) {
            throw ApiException.conflict("INSTALLMENT_LIMIT_REACHED",
                    "This scheme permits " + maxInstallments + " instalment"
                            + (maxInstallments == 1 ? "" : "s")
                            + ". No further instalment can be recorded.");
        }

        BigDecimal amount = requireAmount(request == null ? null : request.amount());
        PaymentStatus paymentStatus = request == null ? null : request.paymentStatus();
        if (paymentStatus == null) {
            throw ApiException.badRequest("PAYMENT_STATUS_REQUIRED",
                    "Select the payment status for this instalment.");
        }
        LocalDate disbursementDate = request.disbursementDate();
        validatePaymentDate(paymentStatus, disbursementDate);

        BigDecimal scheduled = sumScheduled(benefits);
        BigDecimal projected = scheduled.add(amount);
        if (projected.compareTo(entitlement) > 0) {
            throw ApiException.conflict("DISBURSEMENT_EXCEEDS_ENTITLEMENT",
                    "The recorded amount would exceed the scheme entitlement of "
                            + money(entitlement) + ". Only "
                            + money(nonNegative(entitlement.subtract(scheduled)))
                            + " remains available to schedule.");
        }

        int nextInstallmentNo = benefits.stream()
                .mapToInt(Benefit::getInstallmentNo)
                .max()
                .orElse(0) + 1;
        BenefitType benefitType = request.benefitType() == null
                ? scheme.getBenefitType() : request.benefitType();
        UserAccount recorder = findUser(current);

        Benefit benefit = new Benefit(application, nextInstallmentNo, benefitType, amount,
                disbursementDate, recorder);
        benefit.setPaymentStatus(paymentStatus);
        benefit.setPaymentReference(normalizeText(request.paymentReference(), 80));
        benefit.setRemarks(normalizeText(request.remarks(), 500));
        try {
            benefit = benefitRepository.saveAndFlush(benefit);
        } catch (DataIntegrityViolationException ex) {
            throw ApiException.conflict("DUPLICATE_INSTALLMENT",
                    "Another disbursement instalment was recorded at the same time. "
                            + "Reload the application and try again.");
        }
        benefits.add(benefit);

        ApplicationStatus previous = application.getStatus();
        ApplicationStatus nextStatus = resolveStatus(application, benefits);
        if (nextStatus != previous) {
            application.setStatus(nextStatus);
            applicationRepository.saveAndFlush(application);
        }

        recordHistory(application, previous, nextStatus, ApplicationAction.DISBURSEMENT_RECORDED,
                recordMessage(benefit), current, RoleCode.DISBURSEMENT_OFFICER);
        auditService.recordCurrent(AuditAction.DISBURSEMENT_RECORDED, "Benefit", benefit.getId(),
                null, auditValue(application, benefit));
        notifyBeneficiary(application, "Disbursement recorded",
                "Instalment " + benefit.getInstallmentNo() + " of " + money(benefit.getAmount())
                        + " was recorded for application " + application.getApplicationNo()
                        + " with status " + benefit.getPaymentStatus().name() + ".");
        return toResponse(benefit);
    }

    @Transactional
    public DisbursementResponse update(Long benefitId, UpdateDisbursementRequest request) {
        AppUserDetails current = requireDisbursementOfficer();
        Benefit benefit = benefitRepository.findById(benefitId)
                .orElseThrow(() -> ApiException.notFound(
                        "No disbursement with id " + benefitId + "."));
        Application application = findForUpdate(benefit.getApplication().getId());
        if (application.getStatus() == ApplicationStatus.CLOSED) {
            throw ApiException.conflict("APPLICATION_CLOSED",
                    "This application is closed. Its disbursement records cannot be changed.");
        }
        if (!UPDATABLE_STATUSES.contains(application.getStatus())) {
            throw invalidTransition(application, "update a disbursement");
        }
        if (request == null) {
            throw ApiException.badRequest("NO_CHANGES", "No disbursement fields were supplied.");
        }

        BigDecimal entitlement = requireEntitlement(application.getScheme());
        String before = auditValue(application, benefit);
        boolean changed = false;

        if (request.benefitType() != null && request.benefitType() != benefit.getBenefitType()) {
            benefit.setBenefitType(request.benefitType());
            changed = true;
        }
        if (request.amount() != null) {
            BigDecimal amount = requireAmount(request.amount());
            if (amount.compareTo(benefit.getAmount()) != 0) {
                benefit.setAmount(amount);
                changed = true;
            }
        }
        if (request.disbursementDate() != null
                && !request.disbursementDate().equals(benefit.getDisbursementDate())) {
            benefit.setDisbursementDate(request.disbursementDate());
            changed = true;
        }
        if (request.paymentStatus() != null
                && request.paymentStatus() != benefit.getPaymentStatus()) {
            benefit.setPaymentStatus(request.paymentStatus());
            changed = true;
        }
        if (request.paymentReference() != null) {
            String reference = normalizeText(request.paymentReference(), 80);
            if (!Objects.equals(reference, benefit.getPaymentReference())) {
                benefit.setPaymentReference(reference);
                changed = true;
            }
        }
        if (request.remarks() != null) {
            String remarks = normalizeText(request.remarks(), 500);
            if (!Objects.equals(remarks, benefit.getRemarks())) {
                benefit.setRemarks(remarks);
                changed = true;
            }
        }
        if (!changed) {
            throw ApiException.badRequest("NO_CHANGES",
                    "The supplied values match the existing disbursement record.");
        }

        validatePaymentDate(benefit.getPaymentStatus(), benefit.getDisbursementDate());
        List<Benefit> benefits = new ArrayList<>(benefitRepository
                .findByApplicationIdOrderByInstallmentNoAsc(application.getId()));
        BigDecimal scheduled = sumScheduled(benefits);
        if (scheduled.compareTo(entitlement) > 0) {
            throw ApiException.conflict("DISBURSEMENT_EXCEEDS_ENTITLEMENT",
                    "The updated amount would take scheduled disbursements to " + money(scheduled)
                            + ", above the scheme entitlement of " + money(entitlement) + ".");
        }

        benefit = benefitRepository.saveAndFlush(benefit);
        ApplicationStatus previous = application.getStatus();
        ApplicationStatus nextStatus = resolveStatus(application, benefits);
        if (nextStatus != previous) {
            application.setStatus(nextStatus);
            applicationRepository.saveAndFlush(application);
        }

        recordHistory(application, previous, nextStatus, ApplicationAction.DISBURSEMENT_UPDATED,
                updateMessage(benefit), current, RoleCode.DISBURSEMENT_OFFICER);
        auditService.recordCurrent(AuditAction.DISBURSEMENT_UPDATED, "Benefit", benefit.getId(),
                before, auditValue(application, benefit));
        notifyBeneficiary(application, "Disbursement updated",
                "Instalment " + benefit.getInstallmentNo() + " for application "
                        + application.getApplicationNo() + " is now "
                        + benefit.getPaymentStatus().name() + " (" + money(benefit.getAmount())
                        + ").");
        return toResponse(benefit);
    }

    /* ------------------------------------------------------------------ */
    /* Guards and helpers                                                 */
    /* ------------------------------------------------------------------ */

    private AppUserDetails requireDisbursementOfficer() {
        AppUserDetails current = CurrentUser.require();
        if (!current.hasRole(RoleCode.DISBURSEMENT_OFFICER)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "DISBURSEMENT_FORBIDDEN",
                    "Only a disbursement officer can record or update disbursements.");
        }
        return current;
    }

    private Application findApplication(Long id) {
        return applicationRepository.findWorkflowDetailById(id)
                .orElseThrow(() -> ApiException.notFound("No application with id " + id + "."));
    }

    private Application findForUpdate(Long id) {
        return applicationRepository.findForUpdateById(id)
                .orElseThrow(() -> ApiException.notFound("No application with id " + id + "."));
    }

    private void ensureCanView(Application application, AppUserDetails current) {
        if (!canView(application, current)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "DISBURSEMENT_FORBIDDEN",
                    "You do not have permission to view this disbursement history.");
        }
    }

    private static void requireDisbursable(Application application, String action) {
        if (!DISBURSABLE_STATUSES.contains(application.getStatus())) {
            throw invalidTransition(application, action);
        }
    }

    private static ApiException invalidTransition(Application application, String action) {
        return ApiException.conflict("INVALID_STATE_TRANSITION",
                "Application " + application.getApplicationNo() + " cannot " + action
                        + " while it is " + application.getStatus().name() + ".");
    }

    private static BigDecimal requireEntitlement(Scheme scheme) {
        BigDecimal entitlement = scheme.getDefaultBenefitAmount();
        if (entitlement == null || entitlement.compareTo(ZERO) <= 0) {
            throw ApiException.conflict("SCHEME_ENTITLEMENT_NOT_CONFIGURED",
                    "This scheme has no positive fixed benefit amount configured. "
                            + "An authorised scheme manager must configure the entitlement "
                            + "before disbursement can be recorded.");
        }
        return entitlement;
    }

    private static BigDecimal requireAmount(BigDecimal amount) {
        if (amount == null || amount.compareTo(ZERO) <= 0) {
            throw ApiException.badRequest("INVALID_AMOUNT",
                    "Disbursement amount must be greater than zero.");
        }
        if (amount.stripTrailingZeros().scale() > 2) {
            throw ApiException.badRequest("INVALID_AMOUNT",
                    "Disbursement amount may have at most 2 decimal places.");
        }
        return amount.setScale(2, RoundingMode.UNNECESSARY);
    }

    private void validatePaymentDate(PaymentStatus status, LocalDate disbursementDate) {
        if (disbursementDate == null) {
            throw ApiException.badRequest("DISBURSEMENT_DATE_REQUIRED",
                    "Select the disbursement date.");
        }
        if ((status == PaymentStatus.COMPLETED || status == PaymentStatus.PARTIAL)
                && disbursementDate.isAfter(businessDate.today())) {
            throw ApiException.badRequest("FUTURE_PAYMENT_DATE",
                    "A completed or partial payment cannot have a future disbursement date.");
        }
    }

    private static int maxInstallments(Scheme scheme) {
        return scheme.isAllowsInstallments() ? Math.max(scheme.getMaxInstallments(), 1) : 1;
    }

    private static BigDecimal sumScheduled(List<Benefit> benefits) {
        return benefits.stream()
                .filter(benefit -> benefit.getPaymentStatus() != PaymentStatus.FAILED)
                .map(Benefit::getAmount)
                .reduce(ZERO, BigDecimal::add);
    }

    private static BigDecimal nonNegative(BigDecimal value) {
        return value.compareTo(ZERO) < 0 ? ZERO : value;
    }

    private static ApplicationStatus resolveStatus(Application application,
                                                   List<Benefit> benefits) {
        BigDecimal entitlement = application.getScheme().getDefaultBenefitAmount();
        BigDecimal completed = sumByStatus(benefits, PaymentStatus.COMPLETED);
        BigDecimal partial = sumByStatus(benefits, PaymentStatus.PARTIAL);
        boolean fullyPaid = entitlement != null && entitlement.compareTo(ZERO) > 0
                && completed.compareTo(entitlement) >= 0;
        if (fullyPaid) {
            return ApplicationStatus.DISBURSED;
        }
        if (application.getScheme().isAllowsInstallments()
                && (completed.compareTo(ZERO) > 0 || partial.compareTo(ZERO) > 0)) {
            return ApplicationStatus.PARTIALLY_DISBURSED;
        }
        return ApplicationStatus.PENDING_DISBURSEMENT;
    }

    private static BigDecimal sumByStatus(List<Benefit> benefits, PaymentStatus status) {
        return benefits.stream()
                .filter(benefit -> benefit.getPaymentStatus() == status)
                .map(Benefit::getAmount)
                .reduce(ZERO, BigDecimal::add);
    }

    private static String recordMessage(Benefit benefit) {
        return "Instalment " + benefit.getInstallmentNo() + " recorded: "
                + benefit.getBenefitType().name() + " " + money(benefit.getAmount())
                + " dated " + benefit.getDisbursementDate()
                + " with payment status " + benefit.getPaymentStatus().name()
                + (benefit.getPaymentReference() == null ? ""
                : " (reference " + benefit.getPaymentReference() + ")") + ".";
    }

    private static String updateMessage(Benefit benefit) {
        return "Instalment " + benefit.getInstallmentNo() + " updated: "
                + benefit.getBenefitType().name() + " " + money(benefit.getAmount())
                + " dated " + benefit.getDisbursementDate()
                + " with payment status " + benefit.getPaymentStatus().name() + ".";
    }

    private static String auditValue(Application application, Benefit benefit) {
        return application.getApplicationNo()
                + ":INSTALMENT_" + benefit.getInstallmentNo()
                + ":" + benefit.getPaymentStatus().name()
                + ":" + money(benefit.getAmount())
                + (benefit.getPaymentReference() == null ? ""
                : ":" + benefit.getPaymentReference());
    }

    private static String money(BigDecimal amount) {
        return "INR " + amount.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private static String normalizeText(String value, int maxLength) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.length() <= maxLength ? trimmed : trimmed.substring(0, maxLength);
    }

    private static boolean isBeneficiaryOwner(Application application, AppUserDetails current) {
        UserAccount linked = application.getBeneficiary().getUserAccount();
        return linked != null && linked.getId().equals(current.getId());
    }

    private static boolean hasAnyRole(AppUserDetails current, RoleCode... roles) {
        for (RoleCode role : roles) {
            if (current.hasRole(role)) {
                return true;
            }
        }
        return false;
    }

    private UserAccount findUser(AppUserDetails current) {
        return userAccountRepository.findById(current.getId())
                .orElseThrow(() -> ApiException.notFound(
                        "The signed-in account no longer exists."));
    }

    private void recordHistory(Application application, ApplicationStatus fromStatus,
                               ApplicationStatus toStatus, ApplicationAction action,
                               String remarks, AppUserDetails actor, RoleCode actorRole) {
        UserAccount actorEntity = userAccountRepository.getReferenceById(actor.getId());
        historyRepository.save(new ApplicationHistory(application, fromStatus, toStatus,
                action, remarks, actorEntity, actorRole));
    }

    private void notifyBeneficiary(Application application, String title, String message) {
        notificationService.notify(application.getBeneficiary().getUserAccount(),
                NotificationType.DISBURSEMENT_RECORDED, title, message,
                "Application", application.getId());
    }

    private DisbursementResponse toResponse(Benefit benefit) {
        UserAccount recorder = benefit.getRecordedBy();
        Application application = benefit.getApplication();
        return new DisbursementResponse(
                benefit.getId(),
                application.getId(),
                application.getApplicationNo(),
                benefit.getInstallmentNo(),
                benefit.getBenefitType(),
                benefit.getAmount(),
                benefit.getDisbursementDate(),
                benefit.getPaymentStatus(),
                benefit.getPaymentReference(),
                benefit.getRemarks(),
                recorder == null ? null : recorder.getId(),
                recorder == null ? null : recorder.getFullName(),
                benefit.getCreatedAt(),
                benefit.getUpdatedAt());
    }
}
