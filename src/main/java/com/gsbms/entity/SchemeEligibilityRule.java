package com.gsbms.entity;

import com.gsbms.domain.enums.RuleField;
import com.gsbms.domain.enums.RuleOperator;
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

/**
 * A single configurable eligibility condition for a scheme, for example
 * {@code ANNUAL_INCOME LTE 250000}. Rules are data entered by an authorised
 * officer or administrator — never invented in code.
 */
@Entity
@Table(name = "scheme_eligibility_rules")
public class SchemeEligibilityRule extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "scheme_id", nullable = false)
    private Scheme scheme;

    @Enumerated(EnumType.STRING)
    @Column(name = "field_code", nullable = false, length = 30)
    private RuleField fieldCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "operator", nullable = false, length = 10)
    private RuleOperator operator;

    @Column(name = "value1", nullable = false, length = 100)
    private String value1;

    @Column(name = "value2", length = 100)
    private String value2;

    @Column(name = "failure_message", nullable = false, length = 255)
    private String failureMessage;

    @Column(name = "display_order", nullable = false)
    private int displayOrder;

    @Column(name = "active", nullable = false)
    private boolean active = true;

    protected SchemeEligibilityRule() {
    }

    public SchemeEligibilityRule(RuleField fieldCode, RuleOperator operator, String value1,
                                 String value2, String failureMessage, int displayOrder) {
        this.fieldCode = fieldCode;
        this.operator = operator;
        this.value1 = value1;
        this.value2 = value2;
        this.failureMessage = failureMessage;
        this.displayOrder = displayOrder;
    }

    public Long getId() {
        return id;
    }

    public Scheme getScheme() {
        return scheme;
    }

    public void setScheme(Scheme scheme) {
        this.scheme = scheme;
    }

    public RuleField getFieldCode() {
        return fieldCode;
    }

    public void setFieldCode(RuleField fieldCode) {
        this.fieldCode = fieldCode;
    }

    public RuleOperator getOperator() {
        return operator;
    }

    public void setOperator(RuleOperator operator) {
        this.operator = operator;
    }

    public String getValue1() {
        return value1;
    }

    public void setValue1(String value1) {
        this.value1 = value1;
    }

    public String getValue2() {
        return value2;
    }

    public void setValue2(String value2) {
        this.value2 = value2;
    }

    public String getFailureMessage() {
        return failureMessage;
    }

    public void setFailureMessage(String failureMessage) {
        this.failureMessage = failureMessage;
    }

    public int getDisplayOrder() {
        return displayOrder;
    }

    public void setDisplayOrder(int displayOrder) {
        this.displayOrder = displayOrder;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }
}