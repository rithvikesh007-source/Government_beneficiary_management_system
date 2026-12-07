package com.gsbms.service;

import com.gsbms.repository.BeneficiaryRepository;
import java.util.Locale;
import org.springframework.stereotype.Service;

/**
 * Allocates sequential beneficiary codes such as {@code BEN-2026-0001}.
 *
 * <p>The database unique constraint is the final authority; the existence probe
 * makes collisions unlikely while keeping the format human-readable.</p>
 */
@Service
public class BeneficiaryCodeAllocator {

    private final BeneficiaryRepository beneficiaryRepository;
    private final BusinessDate businessDate;

    public BeneficiaryCodeAllocator(BeneficiaryRepository beneficiaryRepository,
                                    BusinessDate businessDate) {
        this.beneficiaryRepository = beneficiaryRepository;
        this.businessDate = businessDate;
    }

    public String nextCode() {
        int year = businessDate.today().getYear();
        String prefix = "BEN-" + year + "-";
        long existing = beneficiaryRepository.countByBeneficiaryCodeStartingWith(prefix);
        for (long sequence = existing + 1; sequence < existing + 10_000; sequence++) {
            String candidate = String.format(Locale.ROOT, "BEN-%d-%04d", year, sequence);
            if (!beneficiaryRepository.existsByBeneficiaryCode(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("Unable to allocate a beneficiary code for " + year);
    }
}