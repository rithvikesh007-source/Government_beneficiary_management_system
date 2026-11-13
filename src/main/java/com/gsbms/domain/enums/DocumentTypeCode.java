package com.gsbms.domain.enums;

/**
 * Controlled vocabulary of document types. Scheme configuration references
 * these codes; free-text document types are deliberately avoided so that
 * verification rules stay checkable.
 */
public enum DocumentTypeCode {
    IDENTITY_PROOF,
    INCOME_CERTIFICATE,
    RESIDENCE_PROOF,
    BANK_PASSBOOK,
    PHOTO,
    DISABILITY_CERTIFICATE,
    STUDENT_PROOF,
    LAND_RECORD,
    OTHER
}