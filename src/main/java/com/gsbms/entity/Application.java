package com.gsbms.entity;

import com.gsbms.domain.enums.ApplicationStatus;
import com.gsbms.domain.enums.EligibilityResult;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;

/**
 * A beneficiary's claim against a scheme.
 *
 * <p>The database additionally carries a generated column and unique key that
 * enforce at most one active application per beneficiary and scheme. That
 * column is intentionally not mapped here; the workflow service checks the
 * same rule before insert and the constraint remains as defence in depth.</p>
 */
@Entity
@Table(name = "applications")
public class Application extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "application_no", nullable = false, unique = true, length = 24)
    private String applicationNo;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "beneficiary_id", nullable = false)
    private Beneficiary beneficiary;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "scheme_id", nullable = false)
    private Scheme scheme;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private ApplicationStatus status = ApplicationStatus.DRAFT;

    @Column(name = "submitted_at")
    private Instant submittedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "eligibility_result", nullable = false, length = 20)
    private EligibilityResult eligibilityResult = EligibilityResult.NOT_EVALUATED;

    @Column(name = "eligibility_checked_at")
    private Instant eligibilityCheckedAt;

    @Column(name = "eligibility_details", columnDefinition = "TEXT")
    private String eligibilityDetails;

    /** Applicant data frozen at submission time, stored as a JSON document. */
    @Column(name = "beneficiary_snapshot", nullable = false, columnDefinition = "TEXT")
    private String beneficiarySnapshot;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assigned_verifier_id")
    private UserAccount assignedVerifier;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assigned_officer_id")
    private UserAccount assignedOfficer;

    @Column(name = "verified_at")
    private Instant verifiedAt;

    @Column(name = "verification_remarks", length = 1000)
    private String verificationRemarks;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Column(name = "decision_remarks", length = 1000)
    private String decisionRemarks;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "decided_by")
    private UserAccount decidedBy;

    @Column(name = "correction_count", nullable = false)
    private int correctionCount;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected Application() {
    }

    public Application(String applicationNo, Beneficiary beneficiary, Scheme scheme) {
        this.applicationNo = applicationNo;
        this.beneficiary = beneficiary;
        this.scheme = scheme;
    }

    public Long getId() {
        return id;
    }

    public String getApplicationNo() {
        return applicationNo;
    }

    public void setApplicationNo(String applicationNo) {
        this.applicationNo = applicationNo;
    }

    public Beneficiary getBeneficiary() {
        return beneficiary;
    }

    public void setBeneficiary(Beneficiary beneficiary) {
        this.beneficiary = beneficiary;
    }

    public Scheme getScheme() {
        return scheme;
    }

    public void setScheme(Scheme scheme) {
        this.scheme = scheme;
    }

    public ApplicationStatus getStatus() {
        return status;
    }

    public void setStatus(ApplicationStatus status) {
        this.status = status;
    }

    public Instant getSubmittedAt() {
        return submittedAt;
    }

    public void setSubmittedAt(Instant submittedAt) {
        this.submittedAt = submittedAt;
    }

    public EligibilityResult getEligibilityResult() {
        return eligibilityResult;
    }

    public void setEligibilityResult(EligibilityResult eligibilityResult) {
        this.eligibilityResult = eligibilityResult;
    }

    public Instant getEligibilityCheckedAt() {
        return eligibilityCheckedAt;
    }

    public void setEligibilityCheckedAt(Instant eligibilityCheckedAt) {
        this.eligibilityCheckedAt = eligibilityCheckedAt;
    }

    public String getEligibilityDetails() {
        return eligibilityDetails;
    }

    public void setEligibilityDetails(String eligibilityDetails) {
        this.eligibilityDetails = eligibilityDetails;
    }

    public String getBeneficiarySnapshot() {
        return beneficiarySnapshot;
    }

    public void setBeneficiarySnapshot(String beneficiarySnapshot) {
        this.beneficiarySnapshot = beneficiarySnapshot;
    }

    public UserAccount getAssignedVerifier() {
        return assignedVerifier;
    }

    public void setAssignedVerifier(UserAccount assignedVerifier) {
        this.assignedVerifier = assignedVerifier;
    }

    public UserAccount getAssignedOfficer() {
        return assignedOfficer;
    }

    public void setAssignedOfficer(UserAccount assignedOfficer) {
        this.assignedOfficer = assignedOfficer;
    }

    public Instant getVerifiedAt() {
        return verifiedAt;
    }

    public void setVerifiedAt(Instant verifiedAt) {
        this.verifiedAt = verifiedAt;
    }

    public String getVerificationRemarks() {
        return verificationRemarks;
    }

    public void setVerificationRemarks(String verificationRemarks) {
        this.verificationRemarks = verificationRemarks;
    }

    public Instant getReviewedAt() {
        return reviewedAt;
    }

    public void setReviewedAt(Instant reviewedAt) {
        this.reviewedAt = reviewedAt;
    }

    public String getDecisionRemarks() {
        return decisionRemarks;
    }

    public void setDecisionRemarks(String decisionRemarks) {
        this.decisionRemarks = decisionRemarks;
    }

    public UserAccount getDecidedBy() {
        return decidedBy;
    }

    public void setDecidedBy(UserAccount decidedBy) {
        this.decidedBy = decidedBy;
    }

    public int getCorrectionCount() {
        return correctionCount;
    }

    public void setCorrectionCount(int correctionCount) {
        this.correctionCount = correctionCount;
    }

    public long getVersion() {
        return version;
    }
}