package com.gsbms.controller;

import com.gsbms.domain.enums.ApplicationStatus;
import com.gsbms.domain.enums.BeneficiaryCategory;
import com.gsbms.domain.enums.BeneficiaryStatus;
import com.gsbms.domain.enums.EligibilityResult;
import com.gsbms.domain.enums.PaymentStatus;
import com.gsbms.domain.enums.SchemeStatus;
import com.gsbms.dto.common.PageResponse;
import com.gsbms.dto.report.ApplicationReportRow;
import com.gsbms.dto.report.ApplicationStatusCount;
import com.gsbms.dto.report.BeneficiaryReportRow;
import com.gsbms.dto.report.DashboardResponse;
import com.gsbms.dto.report.DisbursementReportRow;
import com.gsbms.dto.report.DisbursementSummaryRow;
import com.gsbms.dto.report.SchemeApplicationCount;
import com.gsbms.dto.report.SchemeReportRow;
import com.gsbms.service.ReportService;
import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Report and CSV endpoints. Each method declares the roles it serves and the
 * service repeats the check, so a hidden button is never the only guard.
 */
@RestController
@RequestMapping("/api/reports")
public class ReportController {

    private static final MediaType CSV = MediaType.parseMediaType("text/csv;charset=UTF-8");

    private final ReportService reportService;

    public ReportController(ReportService reportService) {
        this.reportService = reportService;
    }

    /* ------------------------------------------------------------------ */
    /* Aggregates                                                          */
    /* ------------------------------------------------------------------ */

    /**
     * Role-shaped dashboard for every signed-in account. The payload itself is
     * shaped by the caller's role, so a beneficiary never receives
     * organisation-wide figures.
     */
    @GetMapping("/dashboard")
    public DashboardResponse dashboard() {
        return reportService.dashboard();
    }

    @GetMapping("/applications/by-status")
    @PreAuthorize("hasAnyRole('ADMINISTRATOR','REPORT_OFFICER')")
    public List<ApplicationStatusCount> applicationsByStatus() {
        return reportService.applicationsByStatus();
    }

    @GetMapping("/applications/by-scheme")
    @PreAuthorize("hasAnyRole('ADMINISTRATOR','REPORT_OFFICER')")
    public List<SchemeApplicationCount> applicationsByScheme() {
        return reportService.applicationsByScheme();
    }

    @GetMapping("/disbursements/summary")
    @PreAuthorize("hasAnyRole('ADMINISTRATOR','REPORT_OFFICER','DISBURSEMENT_OFFICER')")
    public List<DisbursementSummaryRow> disbursementSummary() {
        return reportService.disbursementSummary();
    }

    /* ------------------------------------------------------------------ */
    /* Registers                                                           */
    /* ------------------------------------------------------------------ */

    @GetMapping("/applications")
    @PreAuthorize("hasAnyRole('ADMINISTRATOR','REPORT_OFFICER','DATA_ENTRY_OPERATOR',"
            + "'VERIFIER','SCHEME_OFFICER','DISBURSEMENT_OFFICER')")
    public PageResponse<ApplicationReportRow> applications(
            @RequestParam(defaultValue = "") String search,
            @RequestParam(required = false) ApplicationStatus status,
            @RequestParam(required = false) Long schemeId,
            @RequestParam(required = false) EligibilityResult eligibility,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return reportService.applicationReport(
                search, status, schemeId, eligibility, from, to, page, size);
    }

    @GetMapping("/beneficiaries")
    @PreAuthorize("hasAnyRole('ADMINISTRATOR','REPORT_OFFICER')")
    public PageResponse<BeneficiaryReportRow> beneficiaries(
            @RequestParam(defaultValue = "") String search,
            @RequestParam(defaultValue = "") String district,
            @RequestParam(required = false) BeneficiaryCategory category,
            @RequestParam(required = false) BeneficiaryStatus status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return reportService.beneficiaryReport(
                search, district, category, status, from, to, page, size);
    }

    @GetMapping("/schemes")
    @PreAuthorize("hasAnyRole('ADMINISTRATOR','REPORT_OFFICER')")
    public List<SchemeReportRow> schemes(
            @RequestParam(required = false) SchemeStatus status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate to) {
        return reportService.schemeReport(status, from, to);
    }

    @GetMapping("/disbursements")
    @PreAuthorize("hasAnyRole('ADMINISTRATOR','REPORT_OFFICER','DISBURSEMENT_OFFICER')")
    public PageResponse<DisbursementReportRow> disbursements(
            @RequestParam(required = false) PaymentStatus status,
            @RequestParam(required = false) Long schemeId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return reportService.disbursementReport(status, schemeId, from, to, page, size);
    }

    /* ------------------------------------------------------------------ */
    /* CSV exports                                                         */
    /* ------------------------------------------------------------------ */

    @GetMapping(value = "/applications/export.csv", produces = "text/csv")
    @PreAuthorize("hasAnyRole('ADMINISTRATOR','REPORT_OFFICER')")
    public ResponseEntity<byte[]> exportApplications(
            @RequestParam(defaultValue = "") String search,
            @RequestParam(required = false) ApplicationStatus status,
            @RequestParam(required = false) Long schemeId,
            @RequestParam(required = false) EligibilityResult eligibility,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate to) {
        return csv("gsbms-applications.csv",
                reportService.exportApplications(search, status, schemeId, eligibility, from, to));
    }

    @GetMapping(value = "/beneficiaries/export.csv", produces = "text/csv")
    @PreAuthorize("hasAnyRole('ADMINISTRATOR','REPORT_OFFICER')")
    public ResponseEntity<byte[]> exportBeneficiaries(
            @RequestParam(defaultValue = "") String search,
            @RequestParam(defaultValue = "") String district,
            @RequestParam(required = false) BeneficiaryCategory category,
            @RequestParam(required = false) BeneficiaryStatus status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate to) {
        return csv("gsbms-beneficiaries.csv",
                reportService.exportBeneficiaries(search, district, category, status, from, to));
    }

    @GetMapping(value = "/schemes/export.csv", produces = "text/csv")
    @PreAuthorize("hasAnyRole('ADMINISTRATOR','REPORT_OFFICER')")
    public ResponseEntity<byte[]> exportSchemes(
            @RequestParam(required = false) SchemeStatus status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate to) {
        return csv("gsbms-schemes.csv", reportService.exportSchemes(status, from, to));
    }

    @GetMapping(value = "/disbursements/export.csv", produces = "text/csv")
    @PreAuthorize("hasAnyRole('ADMINISTRATOR','REPORT_OFFICER')")
    public ResponseEntity<byte[]> exportDisbursements(
            @RequestParam(required = false) PaymentStatus status,
            @RequestParam(required = false) Long schemeId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate to) {
        return csv("gsbms-disbursements.csv",
                reportService.exportDisbursements(status, schemeId, from, to));
    }

    private static ResponseEntity<byte[]> csv(String filename, byte[] body) {
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(filename)
                .build();
        return ResponseEntity.ok()
                .contentType(CSV)
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(body);
    }
}
