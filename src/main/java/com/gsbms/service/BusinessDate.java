package com.gsbms.service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Single source of truth for "today" in the business calendar.
 *
 * <p>Scheme windows, ages, report ranges and future-dated payment checks must
 * agree on the same calendar day. Using the JVM default zone makes the result
 * depend on where the server happens to run; using UTC would flip the day for
 * Indian users late in the evening. The zone is therefore explicit and
 * configurable ({@code app.business-zone}, default {@code Asia/Kolkata}).</p>
 */
@Component
public class BusinessDate {

    private final ZoneId zoneId;

    public BusinessDate(@Value("${app.business-zone:Asia/Kolkata}") String zoneId) {
        this.zoneId = ZoneId.of(zoneId);
    }

    /** Current business-calendar date. */
    public LocalDate today() {
        return LocalDate.now(zoneId);
    }

    /** Calendar date that an audit instant belongs to. */
    public LocalDate on(Instant instant) {
        return instant == null ? null : instant.atZone(zoneId).toLocalDate();
    }

    /** First instant of the supplied day, used for inclusive date filters. */
    public Instant startOfDay(LocalDate date) {
        return date == null ? null : date.atStartOfDay(zoneId).toInstant();
    }

    /** Exclusive upper bound, i.e. the first instant of the following day. */
    public Instant startOfNextDay(LocalDate date) {
        return date == null ? null : date.plusDays(1).atStartOfDay(zoneId).toInstant();
    }

    public ZoneId zoneId() {
        return zoneId;
    }
}
