package com.gsbms.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for the business-calendar helper that keeps scheme windows,
 * payment dates and report ranges on the same day regardless of server zone.
 */
class BusinessDateTest {

    @Test
    @DisplayName("The configured zone is used for today and for audit instants")
    void usesConfiguredZone() {
        BusinessDate businessDate = new BusinessDate("Asia/Kolkata");

        assertThat(businessDate.zoneId()).isEqualTo(ZoneId.of("Asia/Kolkata"));
        assertThat(businessDate.today()).isEqualTo(LocalDate.now(ZoneId.of("Asia/Kolkata")));

        // 2026-11-16T20:30Z is already 2026-11-17 in India.
        Instant lateEveningUtc = Instant.parse("2026-11-16T20:30:00Z");
        assertThat(businessDate.on(lateEveningUtc)).isEqualTo(LocalDate.of(2026, 11, 17));
        assertThat(new BusinessDate("UTC").on(lateEveningUtc))
                .isEqualTo(LocalDate.of(2026, 11, 16));
    }

    @Test
    @DisplayName("Day boundaries are inclusive at the start and exclusive at the next day")
    void computesInclusiveDayBounds() {
        BusinessDate businessDate = new BusinessDate("Asia/Kolkata");
        LocalDate date = LocalDate.of(2026, 3, 31);

        Instant start = businessDate.startOfDay(date);
        Instant next = businessDate.startOfNextDay(date);

        assertThat(start).isEqualTo(
                ZonedDateTime.of(date, LocalTime.MIDNIGHT, ZoneId.of("Asia/Kolkata")).toInstant());
        assertThat(next).isEqualTo(
                ZonedDateTime.of(date.plusDays(1), LocalTime.MIDNIGHT,
                        ZoneId.of("Asia/Kolkata")).toInstant());
        assertThat(next).isAfter(start);
        assertThat(businessDate.on(start)).isEqualTo(date);
        assertThat(businessDate.on(next.minusNanos(1))).isEqualTo(date);
        assertThat(businessDate.on(next)).isEqualTo(date.plusDays(1));
    }

    @Test
    @DisplayName("Null inputs stay null so optional filters can be skipped")
    void handlesNulls() {
        BusinessDate businessDate = new BusinessDate("Asia/Kolkata");

        assertThat(businessDate.on(null)).isNull();
        assertThat(businessDate.startOfDay(null)).isNull();
        assertThat(businessDate.startOfNextDay(null)).isNull();
    }

    @Test
    @DisplayName("A fixed offset zone is honoured")
    void supportsFixedOffsetZones() {
        BusinessDate businessDate = new BusinessDate("+05:30");
        LocalDate date = LocalDate.of(2026, 1, 1);
        Instant start = businessDate.startOfDay(date);

        assertThat(start).isEqualTo(
                ZonedDateTime.of(date, LocalTime.MIDNIGHT, ZoneOffset.ofHoursMinutes(5, 30))
                        .toInstant());
        assertThat(businessDate.on(start)).isEqualTo(date);
    }
}
