package com.gsbms.service;

import com.gsbms.repository.ApplicationRepository;
import java.util.Locale;
import org.springframework.stereotype.Service;

/**
 * Allocates sequential application numbers such as {@code APP-2026-000001}.
 *
 * <p>The unique database constraint remains the final authority; the existence
 * probe keeps the human-readable sequence collision-free in normal use.</p>
 */
@Service
public class ApplicationCodeAllocator {

    private final ApplicationRepository applicationRepository;
    private final BusinessDate businessDate;

    public ApplicationCodeAllocator(ApplicationRepository applicationRepository,
                                    BusinessDate businessDate) {
        this.applicationRepository = applicationRepository;
        this.businessDate = businessDate;
    }

    public String nextCode() {
        int year = businessDate.today().getYear();
        String prefix = "APP-" + year + "-";
        long existing = applicationRepository.countByApplicationNoStartingWith(prefix);
        for (long sequence = existing + 1; sequence < existing + 1_000_000; sequence++) {
            String candidate = String.format(Locale.ROOT, "APP-%d-%06d", year, sequence);
            if (!applicationRepository.existsByApplicationNo(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("Unable to allocate an application number for " + year);
    }
}