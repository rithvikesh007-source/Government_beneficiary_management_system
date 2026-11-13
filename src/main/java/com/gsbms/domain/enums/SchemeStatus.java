package com.gsbms.domain.enums;

/**
 * Scheme lifecycle. Only {@link #ACTIVE} schemes with an open application
 * window accept new applications.
 */
public enum SchemeStatus {
    DRAFT,
    ACTIVE,
    INACTIVE
}