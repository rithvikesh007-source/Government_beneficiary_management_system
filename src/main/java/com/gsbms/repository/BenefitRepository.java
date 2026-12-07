package com.gsbms.repository;

import com.gsbms.domain.enums.PaymentStatus;
import com.gsbms.entity.Benefit;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/** Disbursement instalments recorded against approved applications. */
@Repository
public interface BenefitRepository extends JpaRepository<Benefit, Long> {

    @EntityGraph(attributePaths = {"recordedBy"})
    List<Benefit> findByApplicationIdOrderByInstallmentNoAsc(Long applicationId);

    boolean existsByApplicationIdAndInstallmentNo(Long applicationId, int installmentNo);

    long countByPaymentStatus(PaymentStatus status);

    @Query("""
            select coalesce(sum(b.amount), 0) from Benefit b
            where b.application.id = :applicationId
              and b.paymentStatus = :status
            """)
    BigDecimal sumByApplicationIdAndStatus(@Param("applicationId") Long applicationId,
                                           @Param("status") PaymentStatus status);

    @Query("""
            select coalesce(sum(b.amount), 0) from Benefit b
            where b.application.scheme.id = :schemeId
              and b.paymentStatus = :status
              and b.disbursementDate between :from and :to
            """)
    BigDecimal sumBySchemeAndStatusBetween(@Param("schemeId") Long schemeId,
                                           @Param("status") PaymentStatus status,
                                           @Param("from") LocalDate from,
                                           @Param("to") LocalDate to);

    @Query("""
            select coalesce(sum(b.amount), 0) from Benefit b
            where b.paymentStatus = :status
              and b.disbursementDate between :from and :to
            """)
    BigDecimal sumByStatusBetween(@Param("status") PaymentStatus status,
                                  @Param("from") LocalDate from,
                                  @Param("to") LocalDate to);

    /** Report aggregate: count and total amount per payment status. */
    @Query("""
            select b.paymentStatus as paymentStatus, count(b) as total,
                   coalesce(sum(b.amount), 0) as totalAmount
            from Benefit b
            group by b.paymentStatus
            """)
    List<DisbursementStatusCount> countGroupedByStatus();

    /**
     * Filtered disbursement register. The entity graph loads every label the
     * report needs so that a page of 50 rows does not trigger extra queries.
     */
    @EntityGraph(attributePaths = {"application", "application.beneficiary",
            "application.scheme", "recordedBy"})
    @Query("""
            select b from Benefit b
            where (:status is null or b.paymentStatus = :status)
              and (:schemeId is null or b.application.scheme.id = :schemeId)
              and (:from is null or b.disbursementDate >= :from)
              and (:to is null or b.disbursementDate <= :to)
            order by b.disbursementDate desc, b.id desc
            """)
    Page<Benefit> searchReport(@Param("status") PaymentStatus status,
                               @Param("schemeId") Long schemeId,
                               @Param("from") LocalDate from,
                               @Param("to") LocalDate to,
                               Pageable pageable);

    /** Beneficiary self-dashboard: total received for a payment state. */
    @Query("""
            select coalesce(sum(b.amount), 0) from Benefit b
            where b.application.beneficiary.id = :beneficiaryId
              and b.paymentStatus = :status
            """)
    BigDecimal sumByBeneficiaryAndStatus(@Param("beneficiaryId") Long beneficiaryId,
                                         @Param("status") PaymentStatus status);

    /** Scheme report: completed payment totals per scheme. */
    @Query("""
            select b.application.scheme.id as schemeId,
                   coalesce(sum(case when b.paymentStatus = :completed then b.amount else 0 end), 0)
                       as disbursedAmount,
                   sum(case when b.paymentStatus = :completed then 1 else 0 end)
                       as completedInstalments
            from Benefit b
            where (:from is null or b.disbursementDate >= :from)
              and (:to is null or b.disbursementDate <= :to)
            group by b.application.scheme.id
            """)
    List<SchemeBenefitTotals> schemeBenefitTotals(@Param("completed") PaymentStatus completed,
                                                  @Param("from") LocalDate from,
                                                  @Param("to") LocalDate to);

    /** Projection for {@link #schemeBenefitTotals}. */
    interface SchemeBenefitTotals {
        Long getSchemeId();

        BigDecimal getDisbursedAmount();

        Long getCompletedInstalments();
    }

    /** Projection for {@link #countGroupedByStatus()}. */
    interface DisbursementStatusCount {
        PaymentStatus getPaymentStatus();
        long getTotal();
        BigDecimal getTotalAmount();
    }
}