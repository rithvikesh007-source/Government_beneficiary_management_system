package com.gsbms.service;

import com.gsbms.domain.enums.AuditAction;
import com.gsbms.domain.enums.BenefitType;
import com.gsbms.domain.enums.DocumentTypeCode;
import com.gsbms.domain.enums.RoleCode;
import com.gsbms.domain.enums.RuleField;
import com.gsbms.domain.enums.RuleOperator;
import com.gsbms.domain.enums.SchemeStatus;
import com.gsbms.dto.common.PageResponse;
import com.gsbms.dto.scheme.CreateSchemeRequest;
import com.gsbms.dto.scheme.EligibilityRuleRequest;
import com.gsbms.dto.scheme.EligibilityRuleResponse;
import com.gsbms.dto.scheme.RequiredDocumentRequest;
import com.gsbms.dto.scheme.RequiredDocumentResponse;
import com.gsbms.dto.scheme.SchemeDetailResponse;
import com.gsbms.dto.scheme.SchemeSummaryResponse;
import com.gsbms.dto.scheme.UpdateSchemeRequest;
import com.gsbms.entity.Scheme;
import com.gsbms.entity.SchemeEligibilityRule;
import com.gsbms.entity.SchemeRequiredDocument;
import com.gsbms.entity.UserAccount;
import com.gsbms.exception.ApiException;
import com.gsbms.repository.SchemeRepository;
import com.gsbms.repository.UserAccountRepository;
import com.gsbms.security.AppUserDetails;
import com.gsbms.security.CurrentUser;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Scheme catalogue and configuration.
 *
 * <p>Beneficiaries and operational staff only see active schemes; scheme
 * officers, report officers and administrators also see draft and inactive
 * schemes. Rule and document sets are replaced as a whole so that the stored
 * configuration always matches the reviewed request.</p>
 */
@Service
public class SchemeService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final Set<RoleCode> FULL_VISIBILITY_ROLES = EnumSet.of(
            RoleCode.ADMINISTRATOR, RoleCode.SCHEME_OFFICER, RoleCode.REPORT_OFFICER);

    private final SchemeRepository schemeRepository;
    private final UserAccountRepository userAccountRepository;
    private final SchemeCodeAllocator schemeCodeAllocator;
    private final AuditService auditService;
    private final BusinessDate businessDate;

    public SchemeService(SchemeRepository schemeRepository,
                         UserAccountRepository userAccountRepository,
                         SchemeCodeAllocator schemeCodeAllocator,
                         AuditService auditService,
                         BusinessDate businessDate) {
        this.schemeRepository = schemeRepository;
        this.userAccountRepository = userAccountRepository;
        this.schemeCodeAllocator = schemeCodeAllocator;
        this.auditService = auditService;
        this.businessDate = businessDate;
    }

    @Transactional(readOnly = true)
    public PageResponse<SchemeSummaryResponse> list(String search, SchemeStatus status,
                                                    int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        String normalizedSearch = search == null ? "" : search.trim();
        SchemeStatus effectiveStatus = canViewAllStatuses(CurrentUser.require())
                ? status
                : SchemeStatus.ACTIVE;
        Pageable pageable = PageRequest.of(safePage, safeSize);
        Page<Scheme> result = schemeRepository.search(normalizedSearch, effectiveStatus, pageable);
        return PageResponse.from(result, this::toSummary);
    }

    /** Active schemes only, for applicant scheme pickers. */
    @Transactional(readOnly = true)
    public List<SchemeSummaryResponse> activeSchemes() {
        return schemeRepository.findByStatusOrderByNameAsc(SchemeStatus.ACTIVE).stream()
                .map(this::toSummary)
                .toList();
    }

    @Transactional(readOnly = true)
    public SchemeDetailResponse get(Long id) {
        return toDetail(findVisibleScheme(id));
    }

    @Transactional
    public SchemeDetailResponse create(CreateSchemeRequest request) {
        String name = request.name().trim();
        if (schemeRepository.existsByNameIgnoreCase(name)) {
            throw ApiException.conflict("SCHEME_NAME_TAKEN",
                    "A scheme with this name already exists.");
        }
        validateWindow(request.applicationOpenFrom(), request.applicationOpenTo());
        int maxInstallments = normalizedInstallments(
                request.allowsInstallments(), request.maxInstallments());

        AppUserDetails current = CurrentUser.require();
        Scheme scheme = new Scheme(schemeCodeAllocator.nextCode(), name);
        applyConfiguration(scheme, request.description(), request.eligibilityCriteria(),
                request.benefitDetails(), request.benefitType(), request.defaultBenefitAmount(),
                request.allowsInstallments(), maxInstallments,
                request.applicationOpenFrom(), request.applicationOpenTo());
        scheme.setStatus(SchemeStatus.DRAFT);
        userAccountRepository.findById(current.getId()).ifPresent(scheme::setCreatedBy);
        scheme = schemeRepository.save(scheme);

        auditService.recordCurrent(AuditAction.SCHEME_CREATED, "Scheme", scheme.getId(),
                null, snapshot(scheme));
        return toDetail(scheme);
    }

    @Transactional
    public SchemeDetailResponse update(Long id, UpdateSchemeRequest request) {
        Scheme scheme = findVisibleScheme(id);
        String name = request.name().trim();
        schemeRepository.findByNameIgnoreCase(name).ifPresent(existing -> {
            if (!existing.getId().equals(id)) {
                throw ApiException.conflict("SCHEME_NAME_TAKEN",
                        "A scheme with this name already exists.");
            }
        });
        validateWindow(request.applicationOpenFrom(), request.applicationOpenTo());
        int maxInstallments = normalizedInstallments(
                request.allowsInstallments(), request.maxInstallments());

        String before = snapshot(scheme);
        scheme.setName(name);
        applyConfiguration(scheme, request.description(), request.eligibilityCriteria(),
                request.benefitDetails(), request.benefitType(), request.defaultBenefitAmount(),
                request.allowsInstallments(), maxInstallments,
                request.applicationOpenFrom(), request.applicationOpenTo());
        schemeRepository.saveAndFlush(scheme);

        auditService.recordCurrent(AuditAction.SCHEME_UPDATED, "Scheme", id,
                before, snapshot(scheme));
        return toDetail(scheme);
    }

    @Transactional
    public SchemeDetailResponse changeStatus(Long id, SchemeStatus newStatus) {
        Scheme scheme = findVisibleScheme(id);
        SchemeStatus previous = scheme.getStatus();
        if (previous == newStatus) {
            return toDetail(scheme);
        }
        scheme.setStatus(newStatus);
        schemeRepository.saveAndFlush(scheme);

        auditService.recordCurrent(AuditAction.SCHEME_STATUS_CHANGED, "Scheme", id,
                previous.name(), newStatus.name());
        return toDetail(scheme);
    }

    @Transactional(readOnly = true)
    public List<EligibilityRuleResponse> eligibilityRules(Long id) {
        return sortedRules(findVisibleScheme(id)).stream().map(this::toRule).toList();
    }

    @Transactional
    public List<EligibilityRuleResponse> replaceEligibilityRules(
            Long id, List<EligibilityRuleRequest> requests) {
        Scheme scheme = findVisibleScheme(id);
        EligibilityRuleValidator.validate(requests);

        List<SchemeEligibilityRule> rules = new ArrayList<>();
        for (EligibilityRuleRequest request : requests) {
            String value1 = normalizeRuleValue(
                    request.fieldCode(), request.operator(), request.value1());
            String value2 = request.value2() == null || request.value2().isBlank()
                    ? null
                    : request.value2().trim();
            SchemeEligibilityRule rule = new SchemeEligibilityRule(
                    request.fieldCode(), request.operator(), value1, value2,
                    request.failureMessage().trim(), request.displayOrder());
            rule.setActive(request.active());
            rules.add(rule);
        }
        scheme.replaceEligibilityRules(rules);
        schemeRepository.saveAndFlush(scheme);

        auditService.recordCurrent(AuditAction.SCHEME_RULES_UPDATED, "Scheme", id,
                null, rules.size() + " rule(s) configured");
        return sortedRules(scheme).stream().map(this::toRule).toList();
    }

    @Transactional(readOnly = true)
    public List<RequiredDocumentResponse> requiredDocuments(Long id) {
        return sortedDocuments(findVisibleScheme(id)).stream().map(this::toDocument).toList();
    }

    @Transactional
    public List<RequiredDocumentResponse> replaceRequiredDocuments(
            Long id, List<RequiredDocumentRequest> requests) {
        Scheme scheme = findVisibleScheme(id);

        Set<DocumentTypeCode> seen = EnumSet.noneOf(DocumentTypeCode.class);
        List<SchemeRequiredDocument> documents = new ArrayList<>();
        for (RequiredDocumentRequest request : requests) {
            if (!seen.add(request.documentTypeCode())) {
                throw ApiException.badRequest("DUPLICATE_DOCUMENT_TYPE",
                        "Document type " + request.documentTypeCode()
                                + " is listed more than once.");
            }
            documents.add(new SchemeRequiredDocument(request.documentTypeCode(),
                    request.label().trim(), request.mandatory(), request.displayOrder()));
        }
        scheme.replaceRequiredDocuments(documents);
        schemeRepository.saveAndFlush(scheme);

        auditService.recordCurrent(AuditAction.SCHEME_DOCUMENTS_UPDATED, "Scheme", id,
                null, documents.size() + " document requirement(s) configured");
        return sortedDocuments(scheme).stream().map(this::toDocument).toList();
    }

    private Scheme findVisibleScheme(Long id) {
        Scheme scheme = schemeRepository.findDetailById(id)
                .orElseThrow(() -> ApiException.notFound("No scheme with id " + id + "."));
        if (!canViewAllStatuses(CurrentUser.require())
                && scheme.getStatus() != SchemeStatus.ACTIVE) {
            throw ApiException.notFound("No scheme with id " + id + ".");
        }
        return scheme;
    }

    private static boolean canViewAllStatuses(AppUserDetails current) {
        return current.getRoles().stream().anyMatch(FULL_VISIBILITY_ROLES::contains);
    }

    private static void validateWindow(LocalDate openFrom, LocalDate openTo) {
        if (openFrom != null && openTo != null && openTo.isBefore(openFrom)) {
            throw ApiException.badRequest("INVALID_APPLICATION_WINDOW",
                    "The application closing date cannot be before the opening date.");
        }
    }

    private static int normalizedInstallments(boolean allowsInstallments, int maxInstallments) {
        if (!allowsInstallments) {
            return 1;
        }
        if (maxInstallments < 2) {
            throw ApiException.badRequest("INVALID_INSTALLMENT_CONFIGURATION",
                    "At least two instalments are required when instalments are enabled.");
        }
        return maxInstallments;
    }

    private static void applyConfiguration(Scheme scheme, String description,
                                           String eligibilityCriteria, String benefitDetails,
                                           BenefitType benefitType,
                                           BigDecimal defaultBenefitAmount,
                                           boolean allowsInstallments, int maxInstallments,
                                           LocalDate openFrom, LocalDate openTo) {
        scheme.setDescription(description.trim());
        scheme.setEligibilityCriteria(eligibilityCriteria.trim());
        scheme.setBenefitDetails(benefitDetails.trim());
        scheme.setBenefitType(benefitType);
        scheme.setDefaultBenefitAmount(defaultBenefitAmount);
        scheme.setAllowsInstallments(allowsInstallments);
        scheme.setMaxInstallments(maxInstallments);
        scheme.setApplicationOpenFrom(openFrom);
        scheme.setApplicationOpenTo(openTo);
    }

    private static String normalizeRuleValue(RuleField field, RuleOperator operator,
                                             String value) {
        String trimmed = value.trim();
        if (operator == RuleOperator.IN) {
            return EligibilityRuleValidator.normalizeList(trimmed);
        }
        if (field == RuleField.GENDER || field == RuleField.CATEGORY) {
            return trimmed.toUpperCase(Locale.ROOT);
        }
        return trimmed;
    }

    private static List<SchemeEligibilityRule> sortedRules(Scheme scheme) {
        return scheme.getEligibilityRules().stream()
                .sorted(Comparator.comparingInt(SchemeEligibilityRule::getDisplayOrder)
                        .thenComparing(rule -> rule.getId() == null ? Long.MAX_VALUE : rule.getId()))
                .toList();
    }

    private static List<SchemeRequiredDocument> sortedDocuments(Scheme scheme) {
        return scheme.getRequiredDocuments().stream()
                .sorted(Comparator.comparingInt(SchemeRequiredDocument::getDisplayOrder)
                        .thenComparing(document -> document.getId() == null
                                ? Long.MAX_VALUE : document.getId()))
                .toList();
    }

    private SchemeSummaryResponse toSummary(Scheme scheme) {
        return new SchemeSummaryResponse(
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
                scheme.acceptsApplications(businessDate.today()),
                scheme.getUpdatedAt());
    }

    private SchemeDetailResponse toDetail(Scheme scheme) {
        UserAccount creator = scheme.getCreatedBy();
        List<EligibilityRuleResponse> rules = sortedRules(scheme).stream()
                .map(this::toRule)
                .toList();
        List<RequiredDocumentResponse> documents = sortedDocuments(scheme).stream()
                .map(this::toDocument)
                .toList();
        return new SchemeDetailResponse(
                scheme.getId(),
                scheme.getSchemeCode(),
                scheme.getName(),
                scheme.getDescription(),
                scheme.getEligibilityCriteria(),
                scheme.getBenefitDetails(),
                scheme.getBenefitType(),
                scheme.getDefaultBenefitAmount(),
                scheme.isAllowsInstallments(),
                scheme.getMaxInstallments(),
                scheme.getApplicationOpenFrom(),
                scheme.getApplicationOpenTo(),
                scheme.getStatus(),
                scheme.acceptsApplications(businessDate.today()),
                creator == null ? null : creator.getFullName(),
                scheme.getCreatedAt(),
                scheme.getUpdatedAt(),
                rules,
                documents);
    }

    private EligibilityRuleResponse toRule(SchemeEligibilityRule rule) {
        return new EligibilityRuleResponse(
                rule.getId(),
                rule.getFieldCode(),
                rule.getOperator(),
                rule.getValue1(),
                rule.getValue2(),
                rule.getFailureMessage(),
                rule.getDisplayOrder(),
                rule.isActive());
    }

    private RequiredDocumentResponse toDocument(SchemeRequiredDocument document) {
        return new RequiredDocumentResponse(
                document.getId(),
                document.getDocumentTypeCode(),
                document.getLabel(),
                document.isMandatory(),
                document.getDisplayOrder());
    }

    private static String snapshot(Scheme scheme) {
        return "name=" + scheme.getName()
                + "; benefitType=" + scheme.getBenefitType()
                + "; amount=" + scheme.getDefaultBenefitAmount()
                + "; allowsInstallments=" + scheme.isAllowsInstallments()
                + "; maxInstallments=" + scheme.getMaxInstallments()
                + "; status=" + scheme.getStatus();
    }
}