package com.gsbms.controller;

import com.gsbms.domain.enums.SchemeStatus;
import com.gsbms.dto.common.PageResponse;
import com.gsbms.dto.scheme.CreateSchemeRequest;
import com.gsbms.dto.scheme.EligibilityRuleRequest;
import com.gsbms.dto.scheme.EligibilityRuleResponse;
import com.gsbms.dto.scheme.RequiredDocumentRequest;
import com.gsbms.dto.scheme.RequiredDocumentResponse;
import com.gsbms.dto.scheme.ReplaceEligibilityRulesRequest;
import com.gsbms.dto.scheme.ReplaceRequiredDocumentsRequest;
import com.gsbms.dto.scheme.SchemeDetailResponse;
import com.gsbms.dto.scheme.SchemeSummaryResponse;
import com.gsbms.dto.scheme.UpdateSchemeRequest;
import com.gsbms.dto.scheme.UpdateSchemeStatusRequest;
import com.gsbms.service.SchemeService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Scheme catalogue endpoints. Every authenticated role may browse the catalogue
 * (beneficiaries see active schemes only); configuration is limited to scheme
 * officers and administrators, and status control to administrators.
 */
@RestController
@RequestMapping("/api/schemes")
public class SchemeController {

    private static final String STAFF = "hasAnyRole('SCHEME_OFFICER', 'ADMINISTRATOR', "
            + "'DATA_ENTRY_OPERATOR', 'VERIFIER', 'DISBURSEMENT_OFFICER', 'REPORT_OFFICER')";

    private final SchemeService schemeService;

    public SchemeController(SchemeService schemeService) {
        this.schemeService = schemeService;
    }

    @GetMapping
    public PageResponse<SchemeSummaryResponse> list(
            @RequestParam(defaultValue = "") String search,
            @RequestParam(required = false) SchemeStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return schemeService.list(search, status, page, size);
    }

    @GetMapping("/active")
    public List<SchemeSummaryResponse> active() {
        return schemeService.activeSchemes();
    }

    @GetMapping("/{id}")
    public SchemeDetailResponse get(@PathVariable Long id) {
        return schemeService.get(id);
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('SCHEME_OFFICER', 'ADMINISTRATOR')")
    @ResponseStatus(HttpStatus.CREATED)
    public SchemeDetailResponse create(@Valid @RequestBody CreateSchemeRequest request) {
        return schemeService.create(request);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('SCHEME_OFFICER', 'ADMINISTRATOR')")
    public SchemeDetailResponse update(@PathVariable Long id,
                                       @Valid @RequestBody UpdateSchemeRequest request) {
        return schemeService.update(id, request);
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public SchemeDetailResponse changeStatus(
            @PathVariable Long id,
            @Valid @RequestBody UpdateSchemeStatusRequest request) {
        return schemeService.changeStatus(id, request.status());
    }

    @GetMapping("/{id}/eligibility-rules")
    @PreAuthorize(STAFF)
    public List<EligibilityRuleResponse> eligibilityRules(@PathVariable Long id) {
        return schemeService.eligibilityRules(id);
    }

    @PutMapping("/{id}/eligibility-rules")
    @PreAuthorize("hasAnyRole('SCHEME_OFFICER', 'ADMINISTRATOR')")
    public List<EligibilityRuleResponse> replaceEligibilityRules(
            @PathVariable Long id,
            @Valid @RequestBody ReplaceEligibilityRulesRequest request) {
        List<EligibilityRuleRequest> rules = request.rules();
        return schemeService.replaceEligibilityRules(id, rules);
    }

    @GetMapping("/{id}/required-documents")
    @PreAuthorize(STAFF)
    public List<RequiredDocumentResponse> requiredDocuments(@PathVariable Long id) {
        return schemeService.requiredDocuments(id);
    }

    @PutMapping("/{id}/required-documents")
    @PreAuthorize("hasAnyRole('SCHEME_OFFICER', 'ADMINISTRATOR')")
    public List<RequiredDocumentResponse> replaceRequiredDocuments(
            @PathVariable Long id,
            @Valid @RequestBody ReplaceRequiredDocumentsRequest request) {
        List<RequiredDocumentRequest> documents = request.documents();
        return schemeService.replaceRequiredDocuments(id, documents);
    }
}