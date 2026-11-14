package com.gsbms.controller;

import com.gsbms.domain.enums.ApplicationStatus;
import com.gsbms.dto.application.ApplicationDetailResponse;
import com.gsbms.dto.application.ApplicationHistoryResponse;
import com.gsbms.dto.application.ApplicationSummaryResponse;
import com.gsbms.dto.application.AssignStaffRequest;
import com.gsbms.dto.application.CancelApplicationRequest;
import com.gsbms.dto.application.CreateApplicationRequest;
import com.gsbms.dto.application.DecisionRequest;
import com.gsbms.dto.application.UpdateApplicationRequest;
import com.gsbms.dto.application.VerificationRequest;
import com.gsbms.dto.application.WithdrawApplicationRequest;
import com.gsbms.dto.common.PageResponse;
import com.gsbms.service.ApplicationWorkflowService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Application endpoints. Reads are authenticated and then scoped by role and
 * assignment in the service; every state change is addressed by an explicit
 * action endpoint rather than a free status field.
 */
@RestController
@RequestMapping("/api/applications")
public class ApplicationController {

    private final ApplicationWorkflowService workflowService;

    public ApplicationController(ApplicationWorkflowService workflowService) {
        this.workflowService = workflowService;
    }

    @GetMapping
    public PageResponse<ApplicationSummaryResponse> list(
            @RequestParam(defaultValue = "") String search,
            @RequestParam(required = false) ApplicationStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return workflowService.list(search, status, page, size);
    }

    @GetMapping("/{id}")
    public ApplicationDetailResponse get(@PathVariable Long id) {
        return workflowService.get(id);
    }

    @GetMapping("/{id}/history")
    public List<ApplicationHistoryResponse> history(@PathVariable Long id) {
        return workflowService.history(id);
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('BENEFICIARY', 'DATA_ENTRY_OPERATOR')")
    @ResponseStatus(HttpStatus.CREATED)
    public ApplicationDetailResponse create(
            @Valid @RequestBody CreateApplicationRequest request) {
        return workflowService.create(request);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('BENEFICIARY', 'DATA_ENTRY_OPERATOR')")
    public ApplicationDetailResponse update(@PathVariable Long id,
                                            @Valid @RequestBody UpdateApplicationRequest request) {
        return workflowService.update(id, request);
    }

    @PostMapping("/{id}/submit")
    @PreAuthorize("hasAnyRole('BENEFICIARY', 'DATA_ENTRY_OPERATOR')")
    public ApplicationDetailResponse submit(@PathVariable Long id) {
        return workflowService.submit(id);
    }

    @PostMapping("/{id}/resubmit")
    @PreAuthorize("hasAnyRole('BENEFICIARY', 'DATA_ENTRY_OPERATOR')")
    public ApplicationDetailResponse resubmit(@PathVariable Long id) {
        return workflowService.resubmit(id);
    }

    @PostMapping("/{id}/withdraw")
    @PreAuthorize("hasRole('BENEFICIARY')")
    public ApplicationDetailResponse withdraw(
            @PathVariable Long id,
            @RequestBody(required = false) WithdrawApplicationRequest request) {
        return workflowService.withdraw(id, request);
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public ApplicationDetailResponse cancel(
            @PathVariable Long id,
            @Valid @RequestBody CancelApplicationRequest request) {
        return workflowService.cancel(id, request);
    }

    @PostMapping("/{id}/claim-verification")
    @PreAuthorize("hasRole('VERIFIER')")
    public ApplicationDetailResponse claimVerification(@PathVariable Long id) {
        return workflowService.claimVerification(id);
    }

    @PostMapping("/{id}/assign-verifier")
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public ApplicationDetailResponse assignVerifier(
            @PathVariable Long id,
            @Valid @RequestBody AssignStaffRequest request) {
        return workflowService.assignVerifier(id, request);
    }

    @PostMapping("/{id}/verification")
    @PreAuthorize("hasRole('VERIFIER')")
    public ApplicationDetailResponse verification(
            @PathVariable Long id,
            @Valid @RequestBody VerificationRequest request) {
        return workflowService.verification(id, request);
    }

    @PostMapping("/{id}/claim-review")
    @PreAuthorize("hasRole('SCHEME_OFFICER')")
    public ApplicationDetailResponse claimReview(@PathVariable Long id) {
        return workflowService.claimReview(id);
    }

    @PostMapping("/{id}/assign-officer")
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public ApplicationDetailResponse assignOfficer(
            @PathVariable Long id,
            @Valid @RequestBody AssignStaffRequest request) {
        return workflowService.assignOfficer(id, request);
    }

    @PostMapping("/{id}/decision")
    @PreAuthorize("hasRole('SCHEME_OFFICER')")
    public ApplicationDetailResponse decision(
            @PathVariable Long id,
            @Valid @RequestBody DecisionRequest request) {
        return workflowService.decision(id, request);
    }
}