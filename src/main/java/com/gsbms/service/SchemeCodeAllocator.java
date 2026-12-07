package com.gsbms.service;

import com.gsbms.repository.SchemeRepository;
import java.util.Locale;
import org.springframework.stereotype.Service;

/**
 * Allocates sequential scheme codes such as {@code SCH-2026-007}.
 *
 * <p>The database unique constraint remains the final authority; the existence
 * probe keeps the human-readable sequence collision-free in normal use.</p>
 */
@Service
public class SchemeCodeAllocator {

    private final SchemeRepository schemeRepository;
    private final BusinessDate businessDate;

    public SchemeCodeAllocator(SchemeRepository schemeRepository, BusinessDate businessDate) {
        this.schemeRepository = schemeRepository;
        this.businessDate = businessDate;
    }

    public String nextCode() {
        int year = businessDate.today().getYear();
        String prefix = "SCH-" + year + "-";
        long existing = schemeRepository.countBySchemeCodeStartingWith(prefix);
        for (long sequence = existing + 1; sequence < existing + 10_000; sequence++) {
            String candidate = String.format(Locale.ROOT, "SCH-%d-%03d", year, sequence);
            if (!schemeRepository.existsBySchemeCodeIgnoreCase(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("Unable to allocate a scheme code for " + year);
    }
}