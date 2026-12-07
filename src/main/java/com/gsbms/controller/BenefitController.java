package com.gsbms.controller;

import com.gsbms.dto.disbursement.DisbursementResponse;
import com.gsbms.dto.disbursement.RecordDisbursementRequest;
import com.gsbms.dto.disbursement.UpdateDisbursementRequest;
import com.gsbms.service.DisbursementService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Disbursement endpoints. The service additionally verifies the role and the
 * application lifecycle, so hiding a button in the UI is never the only guard.
 */
@RestController
@RequestMapping("/api")
public class BenefitController {

    private final DisbursementService disbursementService;

    public BenefitController(DisbursementService disbursementService) {
        this.disbursementService = disbursementService;
    }

    @GetMapping("/applications/{applicationId}/benefits")
    public List<DisbursementResponse> list(@PathVariable Long applicationId) {
        return disbursementService.list(applicationId);
    }

    @PostMapping("/applications/{applicationId}/benefits")
    @PreAuthorize("hasRole('DISBURSEMENT_OFFICER')")
    @ResponseStatus(HttpStatus.CREATED)
    public DisbursementResponse record(
            @PathVariable Long applicationId,
            @Valid @RequestBody RecordDisbursementRequest request) {
        return disbursementService.record(applicationId, request);
    }

    @PatchMapping("/benefits/{benefitId}")
    @PreAuthorize("hasRole('DISBURSEMENT_OFFICER')")
    public DisbursementResponse update(
            @PathVariable Long benefitId,
            @Valid @RequestBody UpdateDisbursementRequest request) {
        return disbursementService.update(benefitId, request);
    }
}
