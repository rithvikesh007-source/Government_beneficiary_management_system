package com.gsbms.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gsbms.domain.enums.ApplicationAction;
import com.gsbms.domain.enums.ApplicationStatus;
import com.gsbms.domain.enums.AuditAction;
import com.gsbms.domain.enums.BeneficiaryStatus;
import com.gsbms.domain.enums.DocumentDecision;
import com.gsbms.domain.enums.DocumentStatus;
import com.gsbms.domain.enums.DocumentTypeCode;
import com.gsbms.domain.enums.EligibilityResult;
import com.gsbms.domain.enums.NotificationType;
import com.gsbms.domain.enums.ReviewDecision;
import com.gsbms.domain.enums.RoleCode;
import com.gsbms.domain.enums.SchemeStatus;
import com.gsbms.domain.enums.UserStatus;
import com.gsbms.domain.enums.VerificationOutcome;
import com.gsbms.dto.application.ApplicationBeneficiaryResponse;
import com.gsbms.dto.application.ApplicationDetailResponse;
import com.gsbms.dto.application.ApplicationHistoryResponse;
import com.gsbms.dto.application.ApplicationSchemeResponse;
import com.gsbms.dto.application.ApplicationSummaryResponse;
import com.gsbms.dto.application.AssignStaffRequest;
import com.gsbms.dto.application.CancelApplicationRequest;
import com.gsbms.dto.application.CloseApplicationRequest;
import com.gsbms.dto.application.CreateApplicationRequest;
import com.gsbms.dto.application.DecisionRequest;
import com.gsbms.dto.application.UpdateApplicationRequest;
import com.gsbms.dto.application.VerificationRequest;
import com.gsbms.dto.application.WithdrawApplicationRequest;
import com.gsbms.dto.common.PageResponse;
import com.gsbms.dto.disbursement.DisbursementSummaryResponse;
import com.gsbms.dto.document.DocumentDecisionRequest;
import com.gsbms.dto.document.DocumentFile;
import com.gsbms.dto.document.DocumentResponse;
import com.gsbms.dto.eligibility.EligibilityAssessment;
import com.gsbms.dto.scheme.RequiredDocumentResponse;
import com.gsbms.entity.Application;
import com.gsbms.entity.ApplicationHistory;
import com.gsbms.entity.Beneficiary;
import com.gsbms.entity.Document;
import com.gsbms.entity.Scheme;
import com.gsbms.entity.SchemeRequiredDocument;
import com.gsbms.entity.UserAccount;
import com.gsbms.exception.ApiException;
import com.gsbms.exception.EligibilityBlockedException;
import com.gsbms.repository.ApplicationHistoryRepository;
import com.gsbms.repository.ApplicationRepository;
import com.gsbms.repository.BeneficiaryRepository;
import com.gsbms.repository.DocumentRepository;
import com.gsbms.repository.SchemeRepository;
import com.gsbms.repository.SystemSettingRepository;
import com.gsbms.repository.UserAccountRepository;
import com.gsbms.security.AppUserDetails;
import com.gsbms.security.CurrentUser;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Application lifecycle and role-scoped work queues.
 *
 * <p>The service owns every legal transition. There is no endpoint that accepts
 * a raw status; each action endpoint validates the current state, the caller's
 * relationship to the claim, stage-specific guards, and then writes the
 * application update, its append-only timeline row, the audit event and any
 * beneficiary notification in one transaction.</p>
 */
@Service
public class ApplicationWorkflowService {

    public static final String ELIGIBILITY_BLOCKING_SETTING =
            "applications.eligibility-blocking-enabled";

    private static final int MAX_PAGE_SIZE = 100;
    private static final int MIN_REMARKS = 10;

    /** Mirrors the database generated column that allows one live claim. */
    private static final Set<ApplicationStatus> LIVE_STATUSES = EnumSet.of(
            ApplicationStatus.DRAFT,
            ApplicationStatus.SUBMITTED,
            ApplicationStatus.UNDER_VERIFICATION,
            ApplicationStatus.NEEDS_CORRECTION,
            ApplicationStatus.VERIFIED,
            ApplicationStatus.UNDER_REVIEW,
            ApplicationStatus.APPROVED,
            ApplicationStatus.PENDING_DISBURSEMENT,
            ApplicationStatus.PARTIALLY_DISBURSED,
            ApplicationStatus.DISBURSED);

    private static final Set<ApplicationStatus> DISBURSEMENT_STATUSES = EnumSet.of(
            ApplicationStatus.APPROVED,
            ApplicationStatus.PENDING_DISBURSEMENT,
            ApplicationStatus.PARTIALLY_DISBURSED,
            ApplicationStatus.DISBURSED,
            ApplicationStatus.CLOSED);

    /** Stages in which an advisory eligibility re-check still makes sense. */
    private static final Set<ApplicationStatus> ELIGIBILITY_CHECKABLE_STATUSES = EnumSet.of(
            ApplicationStatus.DRAFT,
            ApplicationStatus.NEEDS_CORRECTION,
            ApplicationStatus.SUBMITTED,
            ApplicationStatus.UNDER_VERIFICATION,
            ApplicationStatus.VERIFIED,
            ApplicationStatus.UNDER_REVIEW);

    private final ApplicationRepository applicationRepository;
    private final ApplicationHistoryRepository historyRepository;
    private final BeneficiaryRepository beneficiaryRepository;
    private final SchemeRepository schemeRepository;
    private final UserAccountRepository userAccountRepository;
    private final DocumentRepository documentRepository;
    private final DocumentStorageService documentStorageService;
    private final SystemSettingRepository systemSettingRepository;
    private final ApplicationCodeAllocator applicationCodeAllocator;
    private final EligibilityService eligibilityService;
    private final DisbursementService disbursementService;
    private final AuditService auditService;
    private final NotificationService notificationService;
    private final ObjectMapper objectMapper;
    private final BusinessDate businessDate;

    public ApplicationWorkflowService(ApplicationRepository applicationRepository,
                                      ApplicationHistoryRepository historyRepository,
                                      BeneficiaryRepository beneficiaryRepository,
                                      SchemeRepository schemeRepository,
                                      UserAccountRepository userAccountRepository,
                                      DocumentRepository documentRepository,
                                      DocumentStorageService documentStorageService,
                                      SystemSettingRepository systemSettingRepository,
                                      ApplicationCodeAllocator applicationCodeAllocator,
                                      EligibilityService eligibilityService,
                                      DisbursementService disbursementService,
                                      AuditService auditService,
                                      NotificationService notificationService,
                                      ObjectMapper objectMapper,
                                      BusinessDate businessDate) {
        this.applicationRepository = applicationRepository;
        this.historyRepository = historyRepository;
        this.beneficiaryRepository = beneficiaryRepository;
        this.schemeRepository = schemeRepository;
        this.userAccountRepository = userAccountRepository;
        this.documentRepository = documentRepository;
        this.documentStorageService = documentStorageService;
        this.systemSettingRepository = systemSettingRepository;
        this.applicationCodeAllocator = applicationCodeAllocator;
        this.eligibilityService = eligibilityService;
        this.disbursementService = disbursementService;
        this.auditService = auditService;
        this.notificationService = notificationService;
        this.objectMapper = objectMapper;
        this.businessDate = businessDate;
    }

    /* ------------------------------------------------------------------ */
    /* Reads                                                              */
    /* ------------------------------------------------------------------ */

    @Transactional(readOnly = true)
    public PageResponse<ApplicationSummaryResponse> list(String search, ApplicationStatus status,
                                                         int page, int size) {
        AppUserDetails current = CurrentUser.require();
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        String query = search == null ? "" : search.trim();
        Pageable pageable = PageRequest.of(safePage, safeSize);

        Page<Application> result;
        if (hasAnyRole(current, RoleCode.ADMINISTRATOR, RoleCode.DATA_ENTRY_OPERATOR,
                RoleCode.REPORT_OFFICER)) {
            result = applicationRepository.searchAll(query, status, pageable);
        } else if (current.hasRole(RoleCode.BENEFICIARY)) {
            Beneficiary beneficiary = beneficiaryRepository
                    .findByUserAccountId(current.getId()).orElse(null);
            if (beneficiary == null) {
                return emptyPage(safePage, safeSize);
            }
            result = applicationRepository.searchByBeneficiary(
                    beneficiary.getId(), query, status, pageable);
        } else if (current.hasRole(RoleCode.VERIFIER)) {
            result = applicationRepository.searchVerifierQueue(current.getId(),
                    ApplicationStatus.SUBMITTED, query, status, pageable);
        } else if (current.hasRole(RoleCode.SCHEME_OFFICER)) {
            result = applicationRepository.searchOfficerQueue(current.getId(),
                    ApplicationStatus.VERIFIED, query, status, pageable);
        } else if (current.hasRole(RoleCode.DISBURSEMENT_OFFICER)) {
            result = applicationRepository.searchDisbursement(
                    DISBURSEMENT_STATUSES, query, status, pageable);
        } else {
            throw forbidden("Your role does not have access to applications.");
        }
        return PageResponse.from(result, this::toSummary);
    }

    @Transactional(readOnly = true)
    public ApplicationDetailResponse get(Long id) {
        Application application = findApplication(id);
        ensureCanRead(application, CurrentUser.require());
        return toDetail(application);
    }

    @Transactional(readOnly = true)
    public List<ApplicationHistoryResponse> history(Long id) {
        Application application = findApplication(id);
        ensureCanRead(application, CurrentUser.require());
        return historyRepository.findTimeline(application.getId()).stream()
                .map(this::toHistory)
                .toList();
    }

    /* ------------------------------------------------------------------ */
    /* Applicant actions                                                  */
    /* ------------------------------------------------------------------ */

    @Transactional
    public ApplicationDetailResponse create(CreateApplicationRequest request) {
        AppUserDetails current = CurrentUser.require();
        Beneficiary beneficiary = resolveBeneficiary(request.beneficiaryId(), current);
        requireActiveBeneficiary(beneficiary);
        Scheme scheme = findActiveScheme(request.schemeId());
        ensureNoLiveDuplicate(beneficiary.getId(), scheme.getId(), null);

        Application application = new Application(applicationCodeAllocator.nextCode(),
                beneficiary, scheme);
        application.setStatus(ApplicationStatus.DRAFT);
        application.setEligibilityResult(EligibilityResult.NOT_EVALUATED);
        application.setBeneficiarySnapshot(writeSnapshot(beneficiary));
        application = applicationRepository.save(application);

        RoleCode actorRole = current.hasRole(RoleCode.BENEFICIARY)
                ? RoleCode.BENEFICIARY : RoleCode.DATA_ENTRY_OPERATOR;
        recordHistory(application, null, ApplicationStatus.DRAFT, ApplicationAction.CREATED,
                "Application created.", current, actorRole);
        auditService.recordCurrent(AuditAction.APPLICATION_CREATED, "Application",
                application.getId(), null, application.getApplicationNo() + ":DRAFT");
        recordEligibility(application, current, actorRole, "draft created");
        return toDetail(application);
    }

    @Transactional
    public ApplicationDetailResponse update(Long id, UpdateApplicationRequest request) {
        AppUserDetails current = CurrentUser.require();
        Application application = findApplication(id);
        ensureOwnerOrCreator(application, current);
        if (application.getStatus() != ApplicationStatus.DRAFT) {
            throw invalidTransition(application, "change the scheme");
        }

        Scheme scheme = findActiveScheme(request.schemeId());
        if (scheme.getId().equals(application.getScheme().getId())) {
            return toDetail(application);
        }
        ensureNoLiveDuplicate(application.getBeneficiary().getId(), scheme.getId(),
                application.getId());

        String previousScheme = application.getScheme().getSchemeCode();
        application.setScheme(scheme);
        application.setBeneficiarySnapshot(writeSnapshot(application.getBeneficiary()));
        applicationRepository.saveAndFlush(application);

        RoleCode actorRole = actorRoleForOwner(application, current);
        recordHistory(application, ApplicationStatus.DRAFT, ApplicationStatus.DRAFT,
                ApplicationAction.UPDATED,
                "Scheme changed from " + previousScheme + " to " + scheme.getSchemeCode() + ".",
                current, actorRole);
        auditService.recordCurrent(AuditAction.APPLICATION_UPDATED, "Application", id,
                previousScheme, scheme.getSchemeCode());
        recordEligibility(application, current, actorRole, "scheme changed");
        return toDetail(application);
    }

    /**
     * Applicant or staff triggers the advisory eligibility check again. The
     * refreshed verdict, its explanation, a timeline row and an audit row are
     * written so the reason for a changed verdict is always traceable.
     */
    @Transactional
    public ApplicationDetailResponse checkEligibility(Long id) {
        AppUserDetails current = CurrentUser.require();
        Application application = findApplication(id);
        ensureCanRead(application, current);
        if (!ELIGIBILITY_CHECKABLE_STATUSES.contains(application.getStatus())) {
            throw ApiException.conflict("ELIGIBILITY_CHECK_CLOSED",
                    "Eligibility can only be re-checked before a decision is made. "
                            + "This application is " + application.getStatus().name() + ".");
        }
        RoleCode actorRole = eligibilityActorRole(application, current);
        recordEligibility(application, current, actorRole, "manual re-check");
        return toDetail(application);
    }

    @Transactional(noRollbackFor = EligibilityBlockedException.class)
    public ApplicationDetailResponse submit(Long id) {
        AppUserDetails current = CurrentUser.require();
        Application application = findApplication(id);
        ensureOwnerOrCreator(application, current);
        if (application.getStatus() != ApplicationStatus.DRAFT) {
            throw invalidTransition(application, "submit");
        }

        requireActiveBeneficiary(application.getBeneficiary());
        Scheme scheme = application.getScheme();
        if (scheme.getStatus() != SchemeStatus.ACTIVE
                || !scheme.acceptsApplications(businessDate.today())) {
            throw ApiException.conflict("SCHEME_NOT_ACCEPTING",
                    "The selected scheme is not accepting applications at this time.");
        }
        EligibilityAssessment eligibility = recordEligibility(application, current,
                actorRoleForOwner(application, current), "submission");
        if (eligibility.result() == EligibilityResult.INELIGIBLE
                && eligibilityBlockingEnabled()) {
            throw new EligibilityBlockedException(blockingMessage(eligibility));
        }
        ensureMandatoryDocumentsPresent(application);

        application.setBeneficiarySnapshot(writeSnapshot(application.getBeneficiary()));
        application.setStatus(ApplicationStatus.SUBMITTED);
        application.setSubmittedAt(now());
        applicationRepository.saveAndFlush(application);

        recordHistory(application, ApplicationStatus.DRAFT, ApplicationStatus.SUBMITTED,
                ApplicationAction.SUBMITTED, "Application submitted by the applicant.",
                current, actorRoleForOwner(application, current));
        auditService.recordCurrent(AuditAction.APPLICATION_SUBMITTED, "Application", id,
                ApplicationStatus.DRAFT.name(), ApplicationStatus.SUBMITTED.name());
        notifyBeneficiary(application, NotificationType.APPLICATION_SUBMITTED,
                "Application submitted",
                "Your application " + application.getApplicationNo() + " for "
                        + scheme.getName() + " has been submitted for verification.");
        return toDetail(application);
    }

    @Transactional
    public ApplicationDetailResponse withdraw(Long id, WithdrawApplicationRequest request) {
        AppUserDetails current = CurrentUser.require();
        Application application = findApplication(id);
        ensureBeneficiaryOwner(application, current);
        if (application.getStatus() != ApplicationStatus.DRAFT
                && application.getStatus() != ApplicationStatus.NEEDS_CORRECTION) {
            throw invalidTransition(application, "withdraw");
        }

        ApplicationStatus previous = application.getStatus();
        String remarks = normalizeRemarks(request == null ? null : request.reason());
        application.setStatus(ApplicationStatus.WITHDRAWN);
        applicationRepository.saveAndFlush(application);

        recordHistory(application, previous, ApplicationStatus.WITHDRAWN,
                ApplicationAction.WITHDRAWN,
                remarks == null ? "Application withdrawn by the applicant." : remarks,
                current, RoleCode.BENEFICIARY);
        auditService.recordCurrent(AuditAction.APPLICATION_WITHDRAWN, "Application", id,
                previous.name(), ApplicationStatus.WITHDRAWN.name());
        return toDetail(application);
    }

    @Transactional(noRollbackFor = EligibilityBlockedException.class)
    public ApplicationDetailResponse resubmit(Long id) {
        AppUserDetails current = CurrentUser.require();
        Application application = findApplication(id);
        ensureOwnerOrCreator(application, current);
        if (application.getStatus() != ApplicationStatus.NEEDS_CORRECTION) {
            throw invalidTransition(application, "resubmit");
        }
        requireActiveBeneficiary(application.getBeneficiary());
        Scheme scheme = application.getScheme();
        if (scheme.getStatus() != SchemeStatus.ACTIVE
                || !scheme.acceptsApplications(businessDate.today())) {
            throw ApiException.conflict("SCHEME_NOT_ACCEPTING",
                    "The selected scheme is not accepting applications at this time.");
        }

        EligibilityAssessment eligibility = recordEligibility(application, current,
                actorRoleForOwner(application, current), "resubmission");
        if (eligibility.result() == EligibilityResult.INELIGIBLE
                && eligibilityBlockingEnabled()) {
            throw new EligibilityBlockedException(blockingMessage(eligibility));
        }

        application.setBeneficiarySnapshot(writeSnapshot(application.getBeneficiary()));
        application.setCorrectionCount(application.getCorrectionCount() + 1);
        application.setStatus(ApplicationStatus.UNDER_VERIFICATION);
        applicationRepository.saveAndFlush(application);

        recordHistory(application, ApplicationStatus.NEEDS_CORRECTION,
                ApplicationStatus.UNDER_VERIFICATION, ApplicationAction.CORRECTION_RESUBMITTED,
                "Corrections resubmitted for verification.",
                current, actorRoleForOwner(application, current));
        auditService.recordCurrent(AuditAction.CORRECTION_RESUBMITTED, "Application", id,
                ApplicationStatus.NEEDS_CORRECTION.name(),
                ApplicationStatus.UNDER_VERIFICATION.name());
        notificationService.notify(application.getAssignedVerifier(), NotificationType.SYSTEM,
                "Application resubmitted",
                "Application " + application.getApplicationNo()
                        + " has been resubmitted and is ready for verification.",
                "Application", application.getId());
        return toDetail(application);
    }

    /* ------------------------------------------------------------------ */
    /* Administrator actions                                              */
    /* ------------------------------------------------------------------ */

    @Transactional
    public ApplicationDetailResponse cancel(Long id, CancelApplicationRequest request) {
        AppUserDetails current = CurrentUser.require();
        Application application = findApplication(id);
        if (application.getStatus().isTerminal()) {
            throw invalidTransition(application, "cancel");
        }
        String reason = requireRemarks(request == null ? null : request.reason(),
                "A cancellation reason is required.");

        ApplicationStatus previous = application.getStatus();
        application.setStatus(ApplicationStatus.CANCELLED);
        applicationRepository.saveAndFlush(application);

        recordHistory(application, previous, ApplicationStatus.CANCELLED,
                ApplicationAction.CANCELLED, reason, current, RoleCode.ADMINISTRATOR);
        auditService.recordCurrent(AuditAction.APPLICATION_CANCELLED, "Application", id,
                previous.name(), ApplicationStatus.CANCELLED.name());
        notifyBeneficiary(application, NotificationType.SYSTEM, "Application cancelled",
                "Application " + application.getApplicationNo()
                        + " was cancelled by an administrator.");
        return toDetail(application);
    }

    /**
     * Administrative closure of a finished claim. Only a fully disbursed or
     * already terminal application may be closed; active work must be cancelled
     * instead so that its reason is captured.
     */
    @Transactional
    public ApplicationDetailResponse close(Long id, CloseApplicationRequest request) {
        AppUserDetails current = CurrentUser.require();
        if (!current.hasRole(RoleCode.ADMINISTRATOR)) {
            throw forbidden("Only an administrator can close an application.");
        }
        Application application = findApplication(id);
        if (application.getStatus() == ApplicationStatus.CLOSED) {
            throw ApiException.conflict("APPLICATION_ALREADY_CLOSED",
                    "Application " + application.getApplicationNo() + " is already closed.");
        }
        if (application.getStatus() != ApplicationStatus.DISBURSED
                && !application.getStatus().isTerminal()) {
            throw invalidTransition(application, "close");
        }

        ApplicationStatus previous = application.getStatus();
        String remarks = normalizeRemarks(request == null ? null : request.reason());
        application.setStatus(ApplicationStatus.CLOSED);
        applicationRepository.saveAndFlush(application);

        recordHistory(application, previous, ApplicationStatus.CLOSED,
                ApplicationAction.CLOSED,
                remarks == null ? "Application closed by an administrator." : remarks,
                current, RoleCode.ADMINISTRATOR);
        auditService.recordCurrent(AuditAction.APPLICATION_CLOSED, "Application", id,
                previous.name(), ApplicationStatus.CLOSED.name());
        notifyBeneficiary(application, NotificationType.SYSTEM, "Application closed",
                "Application " + application.getApplicationNo()
                        + " was closed by an administrator.");
        return toDetail(application);
    }

    @Transactional
    public ApplicationDetailResponse assignVerifier(Long id, AssignStaffRequest request) {
        Application application = findApplication(id);
        if (application.getStatus() != ApplicationStatus.SUBMITTED
                && application.getStatus() != ApplicationStatus.UNDER_VERIFICATION) {
            throw invalidTransition(application, "assign a verifier");
        }
        UserAccount verifier = findAssignableStaff(request.userId(), RoleCode.VERIFIER);

        if (application.getAssignedVerifier() != null
                && application.getAssignedVerifier().getId().equals(verifier.getId())) {
            return toDetail(application);
        }
        return assignVerifier(application, verifier, true, CurrentUser.require());
    }

    @Transactional
    public ApplicationDetailResponse assignOfficer(Long id, AssignStaffRequest request) {
        Application application = findApplication(id);
        if (application.getStatus() != ApplicationStatus.VERIFIED
                && application.getStatus() != ApplicationStatus.UNDER_REVIEW) {
            throw invalidTransition(application, "assign a scheme officer");
        }
        UserAccount officer = findAssignableStaff(request.userId(), RoleCode.SCHEME_OFFICER);

        if (application.getAssignedOfficer() != null
                && application.getAssignedOfficer().getId().equals(officer.getId())) {
            return toDetail(application);
        }
        return assignOfficer(application, officer, true, CurrentUser.require());
    }

    /* ------------------------------------------------------------------ */
    /* Verifier actions                                                   */
    /* ------------------------------------------------------------------ */

    @Transactional
    public ApplicationDetailResponse claimVerification(Long id) {
        AppUserDetails current = CurrentUser.require();
        Application application = findApplication(id);
        if (application.getStatus() != ApplicationStatus.SUBMITTED
                && application.getStatus() != ApplicationStatus.UNDER_VERIFICATION) {
            throw invalidTransition(application, "claim for verification");
        }
        if (application.getAssignedVerifier() != null) {
            if (application.getAssignedVerifier().getId().equals(current.getId())) {
                return toDetail(application);
            }
            throw ApiException.conflict("APPLICATION_ALREADY_ASSIGNED",
                    "Another verifier is already assigned to this application.");
        }
        UserAccount verifier = userAccountRepository.findById(current.getId())
                .orElseThrow(() -> ApiException.notFound("The signed-in account no longer exists."));
        return assignVerifier(application, verifier, false, current);
    }

    @Transactional
    public ApplicationDetailResponse verification(Long id, VerificationRequest request) {
        AppUserDetails current = CurrentUser.require();
        Application application = findApplication(id);
        if (application.getStatus() != ApplicationStatus.UNDER_VERIFICATION) {
            throw invalidTransition(application, "record verification");
        }
        if (application.getAssignedVerifier() == null
                || !application.getAssignedVerifier().getId().equals(current.getId())) {
            throw forbidden("Only the assigned verifier can record this decision.");
        }

        String remarks = normalizeRemarks(request.remarks());
        if (request.outcome() == VerificationOutcome.COMPLETE) {
            ensureMandatoryDocumentsVerified(application);
            application.setStatus(ApplicationStatus.VERIFIED);
            application.setVerifiedAt(now());
            application.setVerificationRemarks(remarks);
            applicationRepository.saveAndFlush(application);

            recordHistory(application, ApplicationStatus.UNDER_VERIFICATION,
                    ApplicationStatus.VERIFIED, ApplicationAction.VERIFIED,
                    remarks == null ? "Documents verified." : remarks,
                    current, RoleCode.VERIFIER);
            auditService.recordCurrent(AuditAction.VERIFICATION_COMPLETED, "Application", id,
                    ApplicationStatus.UNDER_VERIFICATION.name(),
                    ApplicationStatus.VERIFIED.name());
            notifyBeneficiary(application, NotificationType.APPLICATION_VERIFIED,
                    "Application verified",
                    "Your application " + application.getApplicationNo()
                            + " passed document verification and is awaiting officer review.");
        } else {
            String reason = requireRemarks(remarks,
                    "A correction reason of at least 10 characters is required.");
            application.setStatus(ApplicationStatus.NEEDS_CORRECTION);
            application.setVerificationRemarks(reason);
            application.setVerifiedAt(null);
            applicationRepository.saveAndFlush(application);

            recordHistory(application, ApplicationStatus.UNDER_VERIFICATION,
                    ApplicationStatus.NEEDS_CORRECTION, ApplicationAction.CORRECTION_REQUESTED,
                    reason, current, RoleCode.VERIFIER);
            auditService.recordCurrent(AuditAction.CORRECTION_REQUESTED, "Application", id,
                    ApplicationStatus.UNDER_VERIFICATION.name(),
                    ApplicationStatus.NEEDS_CORRECTION.name());
            notifyBeneficiary(application, NotificationType.CORRECTION_REQUESTED,
                    "Correction requested",
                    "Application " + application.getApplicationNo()
                            + " needs correction: " + reason);
        }
        return toDetail(application);
    }

    /* ------------------------------------------------------------------ */
    /* Document actions                                                   */
    /* ------------------------------------------------------------------ */

    @Transactional(readOnly = true)
    public List<DocumentResponse> documents(Long id) {
        Application application = findApplication(id);
        ensureCanRead(application, CurrentUser.require());
        return documentResponses(application);
    }

    @Transactional
    public ApplicationDetailResponse uploadDocument(Long id, DocumentTypeCode documentType,
                                                    MultipartFile file) {
        AppUserDetails current = CurrentUser.require();
        Application application = findApplication(id);
        ensureOwnerOrCreator(application, current);
        if (application.getStatus() != ApplicationStatus.DRAFT
                && application.getStatus() != ApplicationStatus.NEEDS_CORRECTION) {
            throw invalidTransition(application, "upload documents");
        }
        if (documentType == null) {
            throw ApiException.badRequest("DOCUMENT_TYPE_REQUIRED",
                    "Select the document type being uploaded.");
        }
        SchemeRequiredDocument requirement = requirementsByType(application.getScheme())
                .get(documentType);
        if (requirement == null) {
            throw ApiException.badRequest("DOCUMENT_TYPE_NOT_REQUIRED",
                    "The selected scheme does not ask for this document.");
        }

        UserAccount uploader = userAccountRepository.findById(current.getId())
                .orElseThrow(() -> ApiException.notFound("The signed-in account no longer exists."));

        documentRepository
                .findByApplicationIdAndDocumentTypeCodeAndCurrentTrue(application.getId(),
                        documentType)
                .ifPresent(existing -> {
                    existing.setCurrent(false);
                    existing.setStatus(DocumentStatus.SUPERSEDED);
                    documentRepository.save(existing);
                });

        DocumentStorageService.StoredFile stored =
                documentStorageService.store(application.getId(), file);
        int versionNo = documentRepository.findMaxVersionNo(application.getId(), documentType) + 1;
        Document document = new Document(application, documentType, stored.originalFilename(),
                stored.storedFilename(), stored.storagePath(), stored.contentType(),
                stored.sizeBytes(), stored.sha256(), uploader);
        document.setVersionNo(versionNo);
        document.setCurrent(true);
        document.setStatus(DocumentStatus.PENDING);
        try {
            documentRepository.saveAndFlush(document);
        } catch (RuntimeException ex) {
            documentStorageService.deleteQuietly(stored.storagePath());
            throw ex;
        }

        auditService.recordCurrent(AuditAction.DOCUMENT_UPLOADED, "Document", document.getId(),
                null, application.getApplicationNo() + ":" + documentType.name()
                        + ":v" + versionNo);
        return toDetail(application);
    }

    @Transactional
    public ApplicationDetailResponse reviewDocument(Long id, Long documentId,
                                                    DocumentDecisionRequest request) {
        AppUserDetails current = CurrentUser.require();
        Application application = findApplication(id);
        if (application.getStatus() != ApplicationStatus.UNDER_VERIFICATION) {
            throw invalidTransition(application, "review documents");
        }
        if (application.getAssignedVerifier() == null
                || !application.getAssignedVerifier().getId().equals(current.getId())) {
            throw forbidden("Only the assigned verifier can review these documents.");
        }
        Document document = documentRepository.findByIdAndApplicationId(documentId, id)
                .orElseThrow(() -> ApiException.notFound(
                        "No document with id " + documentId + " on this application."));
        if (!document.isCurrent()) {
            throw ApiException.conflict("DOCUMENT_NOT_CURRENT",
                    "Only the current version of a document can be reviewed.");
        }
        if (document.getStatus() != DocumentStatus.PENDING) {
            throw ApiException.conflict("DOCUMENT_ALREADY_REVIEWED",
                    "This document version has already been reviewed.");
        }

        UserAccount reviewer = userAccountRepository.findById(current.getId())
                .orElseThrow(() -> ApiException.notFound("The signed-in account no longer exists."));
        DocumentDecision decision = request == null ? null : request.decision();
        if (decision == null) {
            throw ApiException.badRequest("DOCUMENT_DECISION_REQUIRED",
                    "Select whether the document is verified or rejected.");
        }
        String remarks = normalizeRemarks(request.remarks());
        String label = requirementLabel(application.getScheme(), document.getDocumentTypeCode());

        if (decision == DocumentDecision.REJECT) {
            String reason = requireRemarks(remarks,
                    "A rejection reason of at least 10 characters is required.");
            document.setStatus(DocumentStatus.REJECTED);
            document.setVerificationRemarks(reason);
            document.setVerifiedBy(reviewer);
            document.setVerifiedAt(now());
            documentRepository.saveAndFlush(document);

            recordHistory(application, ApplicationStatus.UNDER_VERIFICATION,
                    ApplicationStatus.UNDER_VERIFICATION, ApplicationAction.DOCUMENT_REJECTED,
                    label + " rejected: " + reason, current, RoleCode.VERIFIER);
            auditService.recordCurrent(AuditAction.DOCUMENT_REJECTED, "Document",
                    document.getId(), DocumentStatus.PENDING.name(), DocumentStatus.REJECTED.name());
            notifyBeneficiary(application, NotificationType.CORRECTION_REQUESTED,
                    "Document rejected",
                    "The document " + label + " for application "
                            + application.getApplicationNo() + " was rejected: " + reason);
        } else {
            document.setStatus(DocumentStatus.VERIFIED);
            document.setVerificationRemarks(remarks);
            document.setVerifiedBy(reviewer);
            document.setVerifiedAt(now());
            documentRepository.saveAndFlush(document);

            recordHistory(application, ApplicationStatus.UNDER_VERIFICATION,
                    ApplicationStatus.UNDER_VERIFICATION, ApplicationAction.DOCUMENT_VERIFIED,
                    remarks == null ? label + " verified." : label + " verified: " + remarks,
                    current, RoleCode.VERIFIER);
            auditService.recordCurrent(AuditAction.DOCUMENT_VERIFIED, "Document",
                    document.getId(), DocumentStatus.PENDING.name(), DocumentStatus.VERIFIED.name());
        }
        return toDetail(application);
    }

    @Transactional
    public DocumentFile downloadDocument(Long id, Long documentId) {
        Application application = findApplication(id);
        ensureCanRead(application, CurrentUser.require());
        Document document = documentRepository.findByIdAndApplicationId(documentId, id)
                .orElseThrow(() -> ApiException.notFound(
                        "No document with id " + documentId + " on this application."));
        DocumentStorageService.StoredContent content = documentStorageService.load(document);
        auditService.recordCurrent(AuditAction.DOCUMENT_DOWNLOADED, "Document", document.getId(),
                null, application.getApplicationNo() + ":v" + document.getVersionNo());
        return new DocumentFile(content.resource(), content.filename(), content.contentType(),
                content.sizeBytes());
    }

    /* ------------------------------------------------------------------ */
    /* Scheme officer actions                                             */
    /* ------------------------------------------------------------------ */

    @Transactional
    public ApplicationDetailResponse claimReview(Long id) {
        AppUserDetails current = CurrentUser.require();
        Application application = findApplication(id);
        if (application.getStatus() != ApplicationStatus.VERIFIED
                && application.getStatus() != ApplicationStatus.UNDER_REVIEW) {
            throw invalidTransition(application, "claim for review");
        }
        if (application.getAssignedOfficer() != null) {
            if (application.getAssignedOfficer().getId().equals(current.getId())) {
                if (application.getStatus() == ApplicationStatus.VERIFIED) {
                    application.setStatus(ApplicationStatus.UNDER_REVIEW);
                    applicationRepository.saveAndFlush(application);
                    recordHistory(application, ApplicationStatus.VERIFIED,
                            ApplicationStatus.UNDER_REVIEW, ApplicationAction.CLAIMED_FOR_REVIEW,
                            "Review started.", current, RoleCode.SCHEME_OFFICER);
                }
                return toDetail(application);
            }
            throw ApiException.conflict("APPLICATION_ALREADY_ASSIGNED",
                    "Another scheme officer is already assigned to this application.");
        }
        UserAccount officer = userAccountRepository.findById(current.getId())
                .orElseThrow(() -> ApiException.notFound("The signed-in account no longer exists."));
        return assignOfficer(application, officer, false, current);
    }

    @Transactional
    public ApplicationDetailResponse decision(Long id, DecisionRequest request) {
        AppUserDetails current = CurrentUser.require();
        Application application = findApplication(id);
        if (application.getStatus() != ApplicationStatus.UNDER_REVIEW) {
            throw invalidTransition(application, "record a decision");
        }
        if (application.getAssignedOfficer() == null
                || !application.getAssignedOfficer().getId().equals(current.getId())) {
            throw forbidden("Only the assigned scheme officer can record this decision.");
        }
        UserAccount decider = userAccountRepository.findById(current.getId())
                .orElseThrow(() -> ApiException.notFound("The signed-in account no longer exists."));
        String remarks = normalizeRemarks(request.remarks());

        switch (request.decision()) {
            case APPROVE -> {
                ensureMandatoryDocumentsVerified(application);
                application.setStatus(ApplicationStatus.PENDING_DISBURSEMENT);
                application.setReviewedAt(now());
                application.setDecisionRemarks(remarks);
                application.setDecidedBy(decider);
                applicationRepository.saveAndFlush(application);

                recordHistory(application, ApplicationStatus.UNDER_REVIEW,
                        ApplicationStatus.APPROVED, ApplicationAction.APPROVED,
                        remarks == null ? "Application approved." : remarks,
                        current, RoleCode.SCHEME_OFFICER);
                recordHistory(application, ApplicationStatus.APPROVED,
                        ApplicationStatus.PENDING_DISBURSEMENT,
                        ApplicationAction.QUEUED_FOR_DISBURSEMENT,
                        "Approved application queued for disbursement.",
                        null, null);
                auditService.recordCurrent(AuditAction.DECISION_APPROVED, "Application", id,
                        ApplicationStatus.UNDER_REVIEW.name(),
                        ApplicationStatus.PENDING_DISBURSEMENT.name());
                notifyBeneficiary(application, NotificationType.APPLICATION_APPROVED,
                        "Application approved",
                        "Your application " + application.getApplicationNo()
                                + " was approved and is queued for disbursement.");
            }
            case REJECT -> {
                String reason = requireRemarks(remarks,
                        "A rejection reason of at least 10 characters is required.");
                application.setStatus(ApplicationStatus.REJECTED);
                application.setReviewedAt(now());
                application.setDecisionRemarks(reason);
                application.setDecidedBy(decider);
                applicationRepository.saveAndFlush(application);

                recordHistory(application, ApplicationStatus.UNDER_REVIEW,
                        ApplicationStatus.REJECTED, ApplicationAction.REJECTED, reason,
                        current, RoleCode.SCHEME_OFFICER);
                auditService.recordCurrent(AuditAction.DECISION_REJECTED, "Application", id,
                        ApplicationStatus.UNDER_REVIEW.name(),
                        ApplicationStatus.REJECTED.name());
                notifyBeneficiary(application, NotificationType.APPLICATION_REJECTED,
                        "Application rejected",
                        "Application " + application.getApplicationNo()
                                + " was rejected: " + reason);
            }
            case REQUEST_CORRECTION -> {
                String reason = requireRemarks(remarks,
                        "A correction reason of at least 10 characters is required.");
                application.setStatus(ApplicationStatus.NEEDS_CORRECTION);
                application.setReviewedAt(null);
                application.setDecisionRemarks(reason);
                application.setDecidedBy(null);
                applicationRepository.saveAndFlush(application);

                recordHistory(application, ApplicationStatus.UNDER_REVIEW,
                        ApplicationStatus.NEEDS_CORRECTION,
                        ApplicationAction.CORRECTION_REQUESTED, reason,
                        current, RoleCode.SCHEME_OFFICER);
                auditService.recordCurrent(AuditAction.CORRECTION_REQUESTED, "Application", id,
                        ApplicationStatus.UNDER_REVIEW.name(),
                        ApplicationStatus.NEEDS_CORRECTION.name());
                notifyBeneficiary(application, NotificationType.CORRECTION_REQUESTED,
                        "Correction requested",
                        "Application " + application.getApplicationNo()
                                + " needs correction: " + reason);
            }
        }
        return toDetail(application);
    }

    /* ------------------------------------------------------------------ */
    /* Assignment helpers                                                 */
    /* ------------------------------------------------------------------ */

    private ApplicationDetailResponse assignVerifier(Application application, UserAccount verifier,
                                                     boolean administrative, AppUserDetails actor) {
        ApplicationStatus previous = application.getStatus();
        application.setAssignedVerifier(verifier);
        if (previous == ApplicationStatus.SUBMITTED) {
            application.setStatus(ApplicationStatus.UNDER_VERIFICATION);
        }
        applicationRepository.saveAndFlush(application);

        String remarks = administrative
                ? "Assigned to " + verifier.getFullName() + " by an administrator."
                : "Claimed for verification by " + verifier.getFullName() + ".";
        recordHistory(application, previous, application.getStatus(),
                ApplicationAction.CLAIMED_FOR_VERIFICATION, remarks, actor,
                administrative ? RoleCode.ADMINISTRATOR : RoleCode.VERIFIER);
        if (administrative) {
            auditService.recordCurrent(AuditAction.VERIFIER_ASSIGNED, "Application",
                    application.getId(), null, verifier.getUsername());
        }
        notificationService.notify(verifier, NotificationType.SYSTEM,
                "Application assigned for verification",
                "Application " + application.getApplicationNo()
                        + " is assigned to you for document verification.",
                "Application", application.getId());
        return toDetail(application);
    }

    private ApplicationDetailResponse assignOfficer(Application application, UserAccount officer,
                                                    boolean administrative, AppUserDetails actor) {
        ApplicationStatus previous = application.getStatus();
        application.setAssignedOfficer(officer);
        if (previous == ApplicationStatus.VERIFIED) {
            application.setStatus(ApplicationStatus.UNDER_REVIEW);
        }
        applicationRepository.saveAndFlush(application);

        String remarks = administrative
                ? "Assigned to " + officer.getFullName() + " by an administrator."
                : "Claimed for review by " + officer.getFullName() + ".";
        recordHistory(application, previous, application.getStatus(),
                ApplicationAction.CLAIMED_FOR_REVIEW, remarks, actor,
                administrative ? RoleCode.ADMINISTRATOR : RoleCode.SCHEME_OFFICER);
        if (administrative) {
            auditService.recordCurrent(AuditAction.OFFICER_ASSIGNED, "Application",
                    application.getId(), null, officer.getUsername());
        }
        notificationService.notify(officer, NotificationType.SYSTEM,
                "Application assigned for review",
                "Application " + application.getApplicationNo()
                        + " is assigned to you for review and decision.",
                "Application", application.getId());
        return toDetail(application);
    }

    /* ------------------------------------------------------------------ */
    /* Access control                                                     */
    /* ------------------------------------------------------------------ */

    private void ensureCanRead(Application application, AppUserDetails current) {
        if (hasAnyRole(current, RoleCode.ADMINISTRATOR, RoleCode.DATA_ENTRY_OPERATOR,
                RoleCode.REPORT_OFFICER)) {
            return;
        }
        if (current.hasRole(RoleCode.BENEFICIARY) && isBeneficiaryOwner(application, current)) {
            return;
        }
        if (current.hasRole(RoleCode.VERIFIER)) {
            if (application.getAssignedVerifier() != null
                    && application.getAssignedVerifier().getId().equals(current.getId())) {
                return;
            }
            if (application.getAssignedVerifier() == null
                    && application.getStatus() == ApplicationStatus.SUBMITTED) {
                return;
            }
        }
        if (current.hasRole(RoleCode.SCHEME_OFFICER)) {
            if (application.getAssignedOfficer() != null
                    && application.getAssignedOfficer().getId().equals(current.getId())) {
                return;
            }
            if (application.getAssignedOfficer() == null
                    && application.getStatus() == ApplicationStatus.VERIFIED) {
                return;
            }
        }
        if (current.hasRole(RoleCode.DISBURSEMENT_OFFICER)
                && DISBURSEMENT_STATUSES.contains(application.getStatus())) {
            return;
        }
        throw forbidden("You do not have a work assignment that permits viewing this application.");
    }

    private void ensureOwnerOrCreator(Application application, AppUserDetails current) {
        if (current.hasRole(RoleCode.BENEFICIARY) && isBeneficiaryOwner(application, current)) {
            return;
        }
        if (current.hasRole(RoleCode.DATA_ENTRY_OPERATOR)
                && historyRepository.existsByApplicationIdAndActionAndActor(
                        application.getId(), ApplicationAction.CREATED, current.getId())) {
            return;
        }
        throw forbidden("Only the applicant or the data entry operator who created the draft "
                + "can perform this action.");
    }

    private void ensureBeneficiaryOwner(Application application, AppUserDetails current) {
        if (isBeneficiaryOwner(application, current)) {
            return;
        }
        throw forbidden("Only the applicant can withdraw this application.");
    }

    private static boolean isBeneficiaryOwner(Application application, AppUserDetails current) {
        UserAccount linked = application.getBeneficiary().getUserAccount();
        return linked != null && linked.getId().equals(current.getId());
    }

    private RoleCode actorRoleForOwner(Application application, AppUserDetails current) {
        return isBeneficiaryOwner(application, current)
                ? RoleCode.BENEFICIARY : RoleCode.DATA_ENTRY_OPERATOR;
    }

    private static boolean hasAnyRole(AppUserDetails current, RoleCode... roles) {
        for (RoleCode role : roles) {
            if (current.hasRole(role)) {
                return true;
            }
        }
        return false;
    }

    /* ------------------------------------------------------------------ */
    /* Guard helpers                                                      */
    /* ------------------------------------------------------------------ */

    private Beneficiary resolveBeneficiary(Long requestedBeneficiaryId, AppUserDetails current) {
        if (current.hasRole(RoleCode.BENEFICIARY)) {
            Beneficiary own = beneficiaryRepository.findByUserAccountId(current.getId())
                    .orElseThrow(() -> ApiException.notFound(
                            "No beneficiary record is linked to this account."));
            if (requestedBeneficiaryId != null && !requestedBeneficiaryId.equals(own.getId())) {
                throw forbidden("A beneficiary can only apply for their own record.");
            }
            return own;
        }
        if (!current.hasRole(RoleCode.DATA_ENTRY_OPERATOR)) {
            throw forbidden("Your role cannot create applications.");
        }
        if (requestedBeneficiaryId == null) {
            throw ApiException.badRequest("BENEFICIARY_REQUIRED",
                    "Select the beneficiary on whose behalf the draft is entered.");
        }
        return beneficiaryRepository.findWithAccountById(requestedBeneficiaryId)
                .orElseThrow(() -> ApiException.notFound(
                        "No beneficiary with id " + requestedBeneficiaryId + "."));
    }

    private Scheme findActiveScheme(Long schemeId) {
        Scheme scheme = schemeRepository.findDetailById(schemeId)
                .orElseThrow(() -> ApiException.notFound("No scheme with id " + schemeId + "."));
        if (scheme.getStatus() != SchemeStatus.ACTIVE) {
            throw ApiException.notFound("No active scheme with id " + schemeId + ".");
        }
        return scheme;
    }

    private static void requireActiveBeneficiary(Beneficiary beneficiary) {
        if (beneficiary.getStatus() != BeneficiaryStatus.ACTIVE) {
            throw ApiException.conflict("BENEFICIARY_INACTIVE",
                    "This beneficiary record is inactive and cannot start or submit applications.");
        }
    }

    private void ensureNoLiveDuplicate(Long beneficiaryId, Long schemeId, Long excludeId) {
        if (applicationRepository.existsLiveDuplicate(
                beneficiaryId, schemeId, LIVE_STATUSES, excludeId)) {
            throw ApiException.conflict("DUPLICATE_APPLICATION",
                    "A live application already exists for this beneficiary and scheme.");
        }
    }

    private void ensureMandatoryDocumentsPresent(Application application) {
        List<SchemeRequiredDocument> mandatory = application.getScheme().getRequiredDocuments()
                .stream()
                .filter(SchemeRequiredDocument::isMandatory)
                .toList();
        if (mandatory.isEmpty()) {
            return;
        }
        Set<DocumentTypeCode> currentTypes = new java.util.HashSet<>(
                documentRepository.findByApplicationIdAndCurrentTrueOrderByDocumentTypeCodeAsc(
                                application.getId())
                        .stream()
                        .map(Document::getDocumentTypeCode)
                        .toList());
        List<String> missing = mandatory.stream()
                .filter(requirement -> !currentTypes.contains(requirement.getDocumentTypeCode()))
                .map(SchemeRequiredDocument::getLabel)
                .toList();
        if (!missing.isEmpty()) {
            throw ApiException.conflict("MANDATORY_DOCUMENTS_MISSING",
                    "Upload the mandatory documents before submitting: "
                            + String.join(", ", missing) + ".");
        }
    }

    private void ensureMandatoryDocumentsVerified(Application application) {
        List<SchemeRequiredDocument> mandatory = application.getScheme().getRequiredDocuments()
                .stream()
                .filter(SchemeRequiredDocument::isMandatory)
                .toList();
        if (mandatory.isEmpty()) {
            return;
        }
        List<Document> currentDocuments =
                documentRepository.findByApplicationIdAndCurrentTrueOrderByDocumentTypeCodeAsc(
                        application.getId());
        Map<DocumentTypeCode, Document> byType = new LinkedHashMap<>();
        for (Document document : currentDocuments) {
            byType.put(document.getDocumentTypeCode(), document);
        }
        List<String> outstanding = new ArrayList<>();
        for (SchemeRequiredDocument requirement : mandatory) {
            Document document = byType.get(requirement.getDocumentTypeCode());
            if (document == null || document.getStatus() != DocumentStatus.VERIFIED) {
                outstanding.add(requirement.getLabel());
            }
        }
        boolean rejected = currentDocuments.stream()
                .anyMatch(document -> document.getStatus() == DocumentStatus.REJECTED);
        if (!outstanding.isEmpty() || rejected) {
            throw ApiException.conflict("DOCUMENTS_NOT_VERIFIED",
                    "Every mandatory document must be present and verified before this stage "
                            + "can complete."
                            + (outstanding.isEmpty() ? ""
                            : " Outstanding: " + String.join(", ", outstanding) + "."));
        }
    }

    private boolean eligibilityBlockingEnabled() {
        return systemSettingRepository.findById(ELIGIBILITY_BLOCKING_SETTING)
                .map(setting -> Boolean.parseBoolean(setting.getSettingValue()))
                .orElse(true);
    }

    /**
     * Recomputes the advisory check, stores the verdict and its explanation,
     * and appends both the timeline row and the audit row.
     */
    private EligibilityAssessment recordEligibility(Application application,
                                                    AppUserDetails actor,
                                                    RoleCode actorRole, String trigger) {
        EligibilityAssessment assessment = eligibilityService.apply(application);
        applicationRepository.saveAndFlush(application);
        recordHistory(application, application.getStatus(), application.getStatus(),
                ApplicationAction.ELIGIBILITY_CHECKED,
                "Advisory eligibility check (" + trigger + "): " + assessment.summary(),
                actor, actorRole);
        auditService.recordCurrent(AuditAction.ELIGIBILITY_CHECKED, "Application",
                application.getId(), null,
                application.getApplicationNo() + ":" + assessment.result().name());
        return assessment;
    }

    private RoleCode eligibilityActorRole(Application application, AppUserDetails current) {
        if (current.hasRole(RoleCode.ADMINISTRATOR)) {
            return RoleCode.ADMINISTRATOR;
        }
        if (current.hasRole(RoleCode.VERIFIER)) {
            return RoleCode.VERIFIER;
        }
        if (current.hasRole(RoleCode.SCHEME_OFFICER)) {
            return RoleCode.SCHEME_OFFICER;
        }
        if (isBeneficiaryOwner(application, current)) {
            return RoleCode.BENEFICIARY;
        }
        if (current.hasRole(RoleCode.DATA_ENTRY_OPERATOR)
                && historyRepository.existsByApplicationIdAndActionAndActor(
                        application.getId(), ApplicationAction.CREATED, current.getId())) {
            return RoleCode.DATA_ENTRY_OPERATOR;
        }
        throw forbidden("Your role cannot run the advisory eligibility check.");
    }

    private static String blockingMessage(EligibilityAssessment assessment) {
        String failures = assessment.rules().stream()
                .filter(rule -> !rule.passed())
                .map(rule -> rule.failureMessage())
                .limit(3)
                .reduce((left, right) -> left + " " + right)
                .orElse("");
        return "The advisory eligibility check does not meet this scheme's configured "
                + "conditions. " + failures
                + " Contact the board if you believe this is incorrect.";
    }

    private UserAccount findAssignableStaff(Long userId, RoleCode requiredRole) {
        UserAccount staff = userAccountRepository.findWithRolesById(userId)
                .orElseThrow(() -> ApiException.notFound("No user account with id " + userId + "."));
        if (!staff.hasRole(requiredRole)) {
            throw ApiException.badRequest("INVALID_ASSIGNEE",
                    "The selected account does not hold the " + requiredRole.name() + " role.");
        }
        if (staff.getStatus() != UserStatus.ACTIVE) {
            throw ApiException.badRequest("INVALID_ASSIGNEE",
                    "The selected account is not active.");
        }
        return staff;
    }

    private static String requireRemarks(String remarks, String message) {
        String value = normalizeRemarks(remarks);
        if (value == null || value.length() < MIN_REMARKS) {
            throw ApiException.badRequest("REMARKS_REQUIRED", message);
        }
        return value;
    }

    private static String normalizeRemarks(String remarks) {
        if (remarks == null || remarks.isBlank()) {
            return null;
        }
        String value = remarks.trim();
        return value.length() > 1000 ? value.substring(0, 1000) : value;
    }

    private static ApiException invalidTransition(Application application, String action) {
        return ApiException.conflict("INVALID_STATE_TRANSITION",
                "Application " + application.getApplicationNo() + " cannot " + action
                        + " while it is " + application.getStatus().name() + ".");
    }

    private static ApiException forbidden(String message) {
        return new ApiException(HttpStatus.FORBIDDEN, "APPLICATION_FORBIDDEN", message);
    }

    /* ------------------------------------------------------------------ */
    /* Persistence and mapping                                            */
    /* ------------------------------------------------------------------ */

    private Application findApplication(Long id) {
        return applicationRepository.findWorkflowDetailById(id)
                .orElseThrow(() -> ApiException.notFound("No application with id " + id + "."));
    }

    private void recordHistory(Application application, ApplicationStatus fromStatus,
                               ApplicationStatus toStatus, ApplicationAction action,
                               String remarks, AppUserDetails actor, RoleCode actorRole) {
        UserAccount actorEntity = actor == null
                ? null
                : userAccountRepository.getReferenceById(actor.getId());
        historyRepository.save(new ApplicationHistory(application, fromStatus, toStatus,
                action, remarks, actorEntity, actorRole));
    }

    private String writeSnapshot(Beneficiary beneficiary) {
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
        snapshot.put("capturedAt", now().toString());
        try {
            return objectMapper.writeValueAsString(snapshot);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Unable to serialise beneficiary snapshot", ex);
        }
    }

    private Map<String, Object> readSnapshot(String json) {
        if (json == null || json.isBlank()) {
            return Map.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<LinkedHashMap<String, Object>>() {
            });
        } catch (JsonProcessingException ex) {
            return Map.of();
        }
    }

    private ApplicationSummaryResponse toSummary(Application application) {
        Beneficiary beneficiary = application.getBeneficiary();
        Scheme scheme = application.getScheme();
        UserAccount verifier = application.getAssignedVerifier();
        UserAccount officer = application.getAssignedOfficer();
        return new ApplicationSummaryResponse(
                application.getId(),
                application.getApplicationNo(),
                beneficiary.getId(),
                beneficiary.getBeneficiaryCode(),
                beneficiary.getFullName(),
                scheme.getId(),
                scheme.getSchemeCode(),
                scheme.getName(),
                application.getStatus(),
                application.getEligibilityResult(),
                verifier == null ? null : verifier.getId(),
                verifier == null ? null : verifier.getFullName(),
                officer == null ? null : officer.getId(),
                officer == null ? null : officer.getFullName(),
                application.getSubmittedAt(),
                application.getCreatedAt(),
                application.getUpdatedAt());
    }

    private ApplicationDetailResponse toDetail(Application application) {
        Beneficiary beneficiary = application.getBeneficiary();
        Scheme scheme = application.getScheme();
        List<ApplicationHistoryResponse> history = historyRepository
                .findTimeline(application.getId()).stream()
                .map(this::toHistory)
                .toList();
        AppUserDetails current = CurrentUser.getOrNull();
        DisbursementSummaryResponse disbursement = current != null
                && disbursementService.canView(application, current)
                ? disbursementService.summaryFor(application) : null;
        return new ApplicationDetailResponse(
                application.getId(),
                application.getApplicationNo(),
                application.getStatus(),
                application.getEligibilityResult(),
                application.getEligibilityCheckedAt(),
                application.getEligibilityDetails() == null
                        ? null : readSnapshot(application.getEligibilityDetails()),
                application.getSubmittedAt(),
                new ApplicationBeneficiaryResponse(
                        beneficiary.getId(),
                        beneficiary.getBeneficiaryCode(),
                        beneficiary.getFullName(),
                        beneficiary.getDateOfBirth(),
                        beneficiary.getAge(businessDate.today()),
                        beneficiary.getGender(),
                        beneficiary.getPhone(),
                        beneficiary.getEmail(),
                        beneficiary.getDistrict(),
                        beneficiary.getState(),
                        beneficiary.getCategory(),
                        beneficiary.getAnnualIncome(),
                        beneficiary.getStatus()),
                new ApplicationSchemeResponse(
                        scheme.getId(),
                        scheme.getSchemeCode(),
                        scheme.getName(),
                        scheme.getBenefitType(),
                        scheme.getDefaultBenefitAmount(),
                        scheme.isAllowsInstallments(),
                        scheme.getMaxInstallments(),
                        scheme.getApplicationOpenFrom(),
                        scheme.getApplicationOpenTo(),
                        scheme.getStatus(),
                        requiredDocumentResponses(scheme)),
                readSnapshot(application.getBeneficiarySnapshot()),
                toStaffRef(application.getAssignedVerifier()),
                toStaffRef(application.getAssignedOfficer()),
                toStaffRef(application.getDecidedBy()),
                application.getVerifiedAt(),
                application.getVerificationRemarks(),
                application.getReviewedAt(),
                application.getDecisionRemarks(),
                application.getCorrectionCount(),
                application.getCreatedAt(),
                application.getUpdatedAt(),
                documentResponses(application),
                history,
                disbursement);
    }

    private static List<RequiredDocumentResponse> requiredDocumentResponses(Scheme scheme) {
        return scheme.getRequiredDocuments().stream()
                .sorted(Comparator.comparingInt(SchemeRequiredDocument::getDisplayOrder)
                        .thenComparing(SchemeRequiredDocument::getDocumentTypeCode))
                .map(requirement -> new RequiredDocumentResponse(
                        requirement.getId(),
                        requirement.getDocumentTypeCode(),
                        requirement.getLabel(),
                        requirement.isMandatory(),
                        requirement.getDisplayOrder()))
                .toList();
    }

    private Map<DocumentTypeCode, SchemeRequiredDocument> requirementsByType(Scheme scheme) {
        Map<DocumentTypeCode, SchemeRequiredDocument> result = new LinkedHashMap<>();
        scheme.getRequiredDocuments().stream()
                .sorted(Comparator.comparingInt(SchemeRequiredDocument::getDisplayOrder)
                        .thenComparing(SchemeRequiredDocument::getDocumentTypeCode))
                .forEach(requirement -> result.put(requirement.getDocumentTypeCode(), requirement));
        return result;
    }

    private String requirementLabel(Scheme scheme, DocumentTypeCode documentType) {
        SchemeRequiredDocument requirement = requirementsByType(scheme).get(documentType);
        return requirement == null ? humanize(documentType) : requirement.getLabel();
    }

    private List<DocumentResponse> documentResponses(Application application) {
        Map<DocumentTypeCode, SchemeRequiredDocument> requirements =
                requirementsByType(application.getScheme());
        return documentRepository
                .findByApplicationIdOrderByDocumentTypeCodeAscVersionNoDesc(application.getId())
                .stream()
                .map(document -> toDocument(document, requirements.get(document.getDocumentTypeCode())))
                .toList();
    }

    private static DocumentResponse toDocument(Document document,
                                               SchemeRequiredDocument requirement) {
        UserAccount uploadedBy = document.getUploadedBy();
        UserAccount verifiedBy = document.getVerifiedBy();
        return new DocumentResponse(
                document.getId(),
                document.getApplication().getId(),
                document.getDocumentTypeCode(),
                requirement == null ? humanize(document.getDocumentTypeCode()) : requirement.getLabel(),
                requirement != null && requirement.isMandatory(),
                document.getOriginalFilename(),
                document.getContentType(),
                document.getSizeBytes(),
                document.getSha256(),
                document.getStatus(),
                document.isCurrent(),
                document.getVersionNo(),
                uploadedBy == null ? null : uploadedBy.getId(),
                uploadedBy == null ? null : uploadedBy.getFullName(),
                document.getCreatedAt(),
                verifiedBy == null ? null : verifiedBy.getId(),
                verifiedBy == null ? null : verifiedBy.getFullName(),
                document.getVerifiedAt(),
                document.getVerificationRemarks());
    }

    private static String humanize(DocumentTypeCode documentType) {
        if (documentType == null) {
            return "Document";
        }
        String words = documentType.name().toLowerCase(Locale.ROOT).replace('_', ' ');
        return Character.toUpperCase(words.charAt(0)) + words.substring(1);
    }

    private ApplicationHistoryResponse toHistory(ApplicationHistory entry) {
        UserAccount actor = entry.getActor();
        return new ApplicationHistoryResponse(
                entry.getId(),
                entry.getFromStatus(),
                entry.getToStatus(),
                entry.getAction(),
                entry.getRemarks(),
                actor == null ? null : actor.getId(),
                actor == null ? null : actor.getFullName(),
                entry.getActorRole(),
                entry.getCreatedAt());
    }

    private static ApplicationDetailResponse.StaffRef toStaffRef(UserAccount account) {
        return account == null ? null
                : new ApplicationDetailResponse.StaffRef(account.getId(), account.getUsername(),
                        account.getFullName());
    }

    private void notifyBeneficiary(Application application, NotificationType type, String title,
                                   String message) {
        notificationService.notify(application.getBeneficiary().getUserAccount(), type, title,
                message, "Application", application.getId());
    }

    private static PageResponse<ApplicationSummaryResponse> emptyPage(int page, int size) {
        return new PageResponse<>(List.of(), page, size, 0, 0, true, true);
    }

    private static Instant now() {
        return Instant.now().truncatedTo(ChronoUnit.MICROS);
    }
}