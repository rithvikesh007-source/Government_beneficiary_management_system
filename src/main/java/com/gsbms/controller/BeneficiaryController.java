package com.gsbms.controller;

import com.gsbms.domain.enums.BeneficiaryStatus;
import com.gsbms.dto.beneficiary.BeneficiaryDetailResponse;
import com.gsbms.dto.beneficiary.BeneficiarySummaryResponse;
import com.gsbms.dto.beneficiary.CreateBeneficiaryRequest;
import com.gsbms.dto.beneficiary.LinkBeneficiaryAccountRequest;
import com.gsbms.dto.beneficiary.UpdateBeneficiaryRequest;
import com.gsbms.dto.beneficiary.UpdateBeneficiaryStatusRequest;
import com.gsbms.dto.beneficiary.UpdateOwnProfileRequest;
import com.gsbms.dto.common.PageResponse;
import com.gsbms.service.BeneficiaryService;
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
 * Beneficiary management endpoints. Directory access is limited to staff roles
 * that work with citizen records, while detail access is additionally scoped by
 * the service for verifier, scheme officer and disbursement assignments.
 */
@RestController
@RequestMapping("/api/beneficiaries")
public class BeneficiaryController {

    private final BeneficiaryService beneficiaryService;

    public BeneficiaryController(BeneficiaryService beneficiaryService) {
        this.beneficiaryService = beneficiaryService;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('DATA_ENTRY_OPERATOR', 'ADMINISTRATOR', 'REPORT_OFFICER')")
    public PageResponse<BeneficiarySummaryResponse> list(
            @RequestParam(defaultValue = "") String search,
            @RequestParam(defaultValue = "") String district,
            @RequestParam(required = false) BeneficiaryStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return beneficiaryService.list(search, district, status, page, size);
    }

    @GetMapping("/districts")
    @PreAuthorize("hasAnyRole('DATA_ENTRY_OPERATOR', 'ADMINISTRATOR', 'REPORT_OFFICER')")
    public List<String> districts() {
        return beneficiaryService.districts();
    }

    @GetMapping("/me")
    @PreAuthorize("hasRole('BENEFICIARY')")
    public BeneficiaryDetailResponse me() {
        return beneficiaryService.getOwn();
    }

    @PutMapping("/me")
    @PreAuthorize("hasRole('BENEFICIARY')")
    public BeneficiaryDetailResponse updateMe(@Valid @RequestBody UpdateOwnProfileRequest request) {
        return beneficiaryService.updateOwn(request);
    }

    @GetMapping("/{id}")
    public BeneficiaryDetailResponse get(@PathVariable Long id) {
        return beneficiaryService.get(id);
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('DATA_ENTRY_OPERATOR', 'ADMINISTRATOR')")
    @ResponseStatus(HttpStatus.CREATED)
    public BeneficiaryDetailResponse create(
            @Valid @RequestBody CreateBeneficiaryRequest request) {
        return beneficiaryService.create(request);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('DATA_ENTRY_OPERATOR', 'ADMINISTRATOR')")
    public BeneficiaryDetailResponse update(
            @PathVariable Long id,
            @Valid @RequestBody UpdateBeneficiaryRequest request) {
        return beneficiaryService.update(id, request);
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public BeneficiaryDetailResponse changeStatus(
            @PathVariable Long id,
            @Valid @RequestBody UpdateBeneficiaryStatusRequest request) {
        return beneficiaryService.changeStatus(id, request.status());
    }

    @PostMapping("/{id}/link-account")
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public BeneficiaryDetailResponse linkAccount(
            @PathVariable Long id,
            @Valid @RequestBody LinkBeneficiaryAccountRequest request) {
        return beneficiaryService.linkAccount(id, request);
    }
}