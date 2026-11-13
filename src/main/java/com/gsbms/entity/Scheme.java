package com.gsbms.entity;

import com.gsbms.domain.enums.BenefitType;
import com.gsbms.domain.enums.SchemeStatus;
import jakarta.persistence.CascadeType;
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
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * A government scheme (fictional in this prototype) with its availability
 * window, benefit configuration, eligibility rule set and required documents.
 */
@Entity
@Table(name = "schemes")
public class Scheme extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "scheme_code", nullable = false, unique = true, length = 20)
    private String schemeCode;

    @Column(name = "name", nullable = false, unique = true, length = 150)
    private String name;

    @Column(name = "description", nullable = false, columnDefinition = "TEXT")
    private String description;

    @Column(name = "eligibility_criteria", nullable = false, columnDefinition = "TEXT")
    private String eligibilityCriteria;

    @Column(name = "benefit_details", nullable = false, columnDefinition = "TEXT")
    private String benefitDetails;

    @Enumerated(EnumType.STRING)
    @Column(name = "benefit_type", nullable = false, length = 30)
    private BenefitType benefitType;

    @Column(name = "default_benefit_amount", precision = 12, scale = 2)
    private BigDecimal defaultBenefitAmount;

    @Column(name = "allows_installments", nullable = false)
    private boolean allowsInstallments;

    @Column(name = "max_installments", nullable = false)
    private int maxInstallments = 1;

    @Column(name = "application_open_from")
    private LocalDate applicationOpenFrom;

    @Column(name = "application_open_to")
    private LocalDate applicationOpenTo;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private SchemeStatus status = SchemeStatus.DRAFT;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by")
    private UserAccount createdBy;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @OneToMany(mappedBy = "scheme", cascade = CascadeType.ALL, orphanRemoval = true,
            fetch = FetchType.LAZY)
    @OrderBy("displayOrder ASC, id ASC")
    private List<SchemeEligibilityRule> eligibilityRules = new ArrayList<>();

    @OneToMany(mappedBy = "scheme", cascade = CascadeType.ALL, orphanRemoval = true,
            fetch = FetchType.LAZY)
    @OrderBy("displayOrder ASC, id ASC")
    private List<SchemeRequiredDocument> requiredDocuments = new ArrayList<>();

    protected Scheme() {
    }

    public Scheme(String schemeCode, String name) {
        this.schemeCode = schemeCode;
        this.name = name;
    }

    public void addEligibilityRule(SchemeEligibilityRule rule) {
        rule.setScheme(this);
        eligibilityRules.add(rule);
    }

    public void addRequiredDocument(SchemeRequiredDocument document) {
        document.setScheme(this);
        requiredDocuments.add(document);
    }

    /**
     * A scheme accepts new applications only when it is active and today falls
     * inside its configured window (null bounds mean unbounded).
     */
    public boolean acceptsApplications(LocalDate onDate) {
        if (status != SchemeStatus.ACTIVE) {
            return false;
        }
        if (applicationOpenFrom != null && onDate.isBefore(applicationOpenFrom)) {
            return false;
        }
        return applicationOpenTo == null || !onDate.isAfter(applicationOpenTo);
    }

    public Long getId() {
        return id;
    }

    public String getSchemeCode() {
        return schemeCode;
    }

    public void setSchemeCode(String schemeCode) {
        this.schemeCode = schemeCode;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getEligibilityCriteria() {
        return eligibilityCriteria;
    }

    public void setEligibilityCriteria(String eligibilityCriteria) {
        this.eligibilityCriteria = eligibilityCriteria;
    }

    public String getBenefitDetails() {
        return benefitDetails;
    }

    public void setBenefitDetails(String benefitDetails) {
        this.benefitDetails = benefitDetails;
    }

    public BenefitType getBenefitType() {
        return benefitType;
    }

    public void setBenefitType(BenefitType benefitType) {
        this.benefitType = benefitType;
    }

    public BigDecimal getDefaultBenefitAmount() {
        return defaultBenefitAmount;
    }

    public void setDefaultBenefitAmount(BigDecimal defaultBenefitAmount) {
        this.defaultBenefitAmount = defaultBenefitAmount;
    }

    public boolean isAllowsInstallments() {
        return allowsInstallments;
    }

    public void setAllowsInstallments(boolean allowsInstallments) {
        this.allowsInstallments = allowsInstallments;
    }

    public int getMaxInstallments() {
        return maxInstallments;
    }

    public void setMaxInstallments(int maxInstallments) {
        this.maxInstallments = maxInstallments;
    }

    public LocalDate getApplicationOpenFrom() {
        return applicationOpenFrom;
    }

    public void setApplicationOpenFrom(LocalDate applicationOpenFrom) {
        this.applicationOpenFrom = applicationOpenFrom;
    }

    public LocalDate getApplicationOpenTo() {
        return applicationOpenTo;
    }

    public void setApplicationOpenTo(LocalDate applicationOpenTo) {
        this.applicationOpenTo = applicationOpenTo;
    }

    public SchemeStatus getStatus() {
        return status;
    }

    public void setStatus(SchemeStatus status) {
        this.status = status;
    }

    public UserAccount getCreatedBy() {
        return createdBy;
    }

    public void setCreatedBy(UserAccount createdBy) {
        this.createdBy = createdBy;
    }

    public long getVersion() {
        return version;
    }

    public List<SchemeEligibilityRule> getEligibilityRules() {
        return eligibilityRules;
    }

    public List<SchemeRequiredDocument> getRequiredDocuments() {
        return requiredDocuments;
    }

    public void replaceEligibilityRules(List<SchemeEligibilityRule> rules) {
        eligibilityRules.clear();
        rules.forEach(this::addEligibilityRule);
    }

    public void replaceRequiredDocuments(List<SchemeRequiredDocument> documents) {
        requiredDocuments.clear();
        documents.forEach(this::addRequiredDocument);
    }
}