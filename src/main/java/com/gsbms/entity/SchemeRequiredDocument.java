package com.gsbms.entity;

import com.gsbms.domain.enums.DocumentTypeCode;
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

/** A document type a scheme requires an applicant to upload. */
@Entity
@Table(name = "scheme_required_documents")
public class SchemeRequiredDocument extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "scheme_id", nullable = false)
    private Scheme scheme;

    @Enumerated(EnumType.STRING)
    @Column(name = "document_type_code", nullable = false, length = 40)
    private DocumentTypeCode documentTypeCode;

    @Column(name = "label", nullable = false, length = 120)
    private String label;

    @Column(name = "mandatory", nullable = false)
    private boolean mandatory = true;

    @Column(name = "display_order", nullable = false)
    private int displayOrder;

    protected SchemeRequiredDocument() {
    }

    public SchemeRequiredDocument(DocumentTypeCode documentTypeCode, String label,
                                  boolean mandatory, int displayOrder) {
        this.documentTypeCode = documentTypeCode;
        this.label = label;
        this.mandatory = mandatory;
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

    public DocumentTypeCode getDocumentTypeCode() {
        return documentTypeCode;
    }

    public void setDocumentTypeCode(DocumentTypeCode documentTypeCode) {
        this.documentTypeCode = documentTypeCode;
    }

    public String getLabel() {
        return label;
    }

    public void setLabel(String label) {
        this.label = label;
    }

    public boolean isMandatory() {
        return mandatory;
    }

    public void setMandatory(boolean mandatory) {
        this.mandatory = mandatory;
    }

    public int getDisplayOrder() {
        return displayOrder;
    }

    public void setDisplayOrder(int displayOrder) {
        this.displayOrder = displayOrder;
    }
}