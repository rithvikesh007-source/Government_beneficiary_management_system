package com.gsbms.domain.enums;

/**
 * Outcome of the automated, configuration-driven eligibility check.
 * This is advisory only and never constitutes an official determination.
 */
public enum EligibilityResult {
    ELIGIBLE,
    INELIGIBLE,
    NOT_EVALUATED
}