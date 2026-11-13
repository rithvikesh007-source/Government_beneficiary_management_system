package com.gsbms.domain.enums;

/**
 * The controlled application lifecycle.
 *
 * <pre>
 * DRAFT → SUBMITTED → UNDER_VERIFICATION → VERIFIED → UNDER_REVIEW
 *       → APPROVED → PENDING_DISBURSEMENT → PARTIALLY_DISBURSED → DISBURSED → CLOSED
 * </pre>
 *
 * {@code NEEDS_CORRECTION} loops back into verification. {@code REJECTED},
 * {@code WITHDRAWN} and {@code CANCELLED} are terminal. Legal transitions are
 * enforced exclusively by the workflow service; this enum only describes the
 * states and provides predicates used by queries and guards.
 */
public enum ApplicationStatus {

    DRAFT,
    SUBMITTED,
    UNDER_VERIFICATION,
    NEEDS_CORRECTION,
    VERIFIED,
    UNDER_REVIEW,
    APPROVED,
    REJECTED,
    PENDING_DISBURSEMENT,
    PARTIALLY_DISBURSED,
    DISBURSED,
    CLOSED,
    WITHDRAWN,
    CANCELLED;

    /** Terminal states free the beneficiary to apply to the same scheme again. */
    public boolean isTerminal() {
        return this == REJECTED || this == CLOSED || this == WITHDRAWN || this == CANCELLED;
    }

    /**
     * Mirrors the database generated column {@code applications.active_pair}:
     * at most one non-terminal application may exist per beneficiary and scheme.
     */
    public boolean isActive() {
        return !isTerminal();
    }

    /** States in which an applicant may still edit the draft or replace documents. */
    public boolean isEditable() {
        return this == DRAFT || this == NEEDS_CORRECTION;
    }

    /** States that count as already decided (no further officer action). */
    public boolean isDecided() {
        return this == APPROVED || this == REJECTED;
    }
}