package com.gsbms.repository;

import com.gsbms.domain.enums.PaymentStatus;
import com.gsbms.entity.Benefit;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/** Disbursement instalments recorded against approved applications. */
@Repository
public interface BenefitRepository extends JpaRepository<Benefit, Long> {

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
}