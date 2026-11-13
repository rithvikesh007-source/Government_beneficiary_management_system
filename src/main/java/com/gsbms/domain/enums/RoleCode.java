package com.gsbms.domain.enums;

/**
 * The seven system roles. Stored in {@code roles.code} and granted through
 * {@code user_role_assignments}. Spring Security authorities are derived as
 * {@code ROLE_<name()>}.
 */
public enum RoleCode {
    BENEFICIARY,
    DATA_ENTRY_OPERATOR,
    VERIFIER,
    SCHEME_OFFICER,
    DISBURSEMENT_OFFICER,
    REPORT_OFFICER,
    ADMINISTRATOR;

    public String authority() {
        return "ROLE_" + name();
    }
}