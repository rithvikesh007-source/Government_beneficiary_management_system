package com.gsbms.exception;

import org.springframework.http.HttpStatus;

/**
 * Raised when the advisory eligibility check blocks a submission. The
 * evaluated result and its timeline row must still be committed, so the
 * submitting transaction marks this exception as non-rollback.
 */
public class EligibilityBlockedException extends ApiException {

    public EligibilityBlockedException(String message) {
        super(HttpStatus.CONFLICT, "APPLICATION_INELIGIBLE", message);
    }
}
