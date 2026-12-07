package com.gsbms.dto.report;

/** A role-shaped work-queue card shown on the dashboard. */
public record QueueCount(
        String code,
        String label,
        long count,
        String link
) {
}
