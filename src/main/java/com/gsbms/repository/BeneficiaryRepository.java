package com.gsbms.repository;

import com.gsbms.domain.enums.BeneficiaryCategory;
import com.gsbms.domain.enums.BeneficiaryStatus;
import com.gsbms.entity.Beneficiary;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/** Citizen records, including lookups used to link self-registered accounts. */
@Repository
public interface BeneficiaryRepository extends JpaRepository<Beneficiary, Long> {

    Optional<Beneficiary> findByBeneficiaryCode(String beneficiaryCode);

    Optional<Beneficiary> findByUserAccountId(Long userAccountId);

    boolean existsByBeneficiaryCode(String beneficiaryCode);

    boolean existsByUserAccountId(Long userAccountId);

    long countByBeneficiaryCodeStartingWith(String prefix);

    boolean existsByPhoneAndDateOfBirth(String phone, LocalDate dateOfBirth);

    long countByStatus(BeneficiaryStatus status);

    @EntityGraph(attributePaths = "userAccount")
    @Query("select b from Beneficiary b where b.id = :id")
    Optional<Beneficiary> findWithAccountById(@Param("id") Long id);

    @EntityGraph(attributePaths = {"userAccount", "createdBy"})
    @Query("select b from Beneficiary b where b.id = :id")
    Optional<Beneficiary> findDetailById(@Param("id") Long id);

    @EntityGraph(attributePaths = "userAccount")
    @Query("select b from Beneficiary b where b.userAccount.id = :userAccountId")
    Optional<Beneficiary> findOwnWithAccount(@Param("userAccountId") Long userAccountId);

    /**
     * Staff directory search. {@code query} is matched against name, code and
     * phone; pass an empty string to skip text filtering. {@code status} and
     * {@code district} are optional.
     */
    @EntityGraph(attributePaths = "userAccount")
    @Query("""
            select b from Beneficiary b
            where (:status is null or b.status = :status)
              and (:district = '' or lower(b.district) = lower(:district))
              and (:query = ''
                   or lower(b.fullName) like lower(concat('%', :query, '%'))
                   or lower(b.beneficiaryCode) like lower(concat('%', :query, '%'))
                   or b.phone like concat('%', :query, '%'))
            order by b.fullName asc
            """)
    Page<Beneficiary> search(@Param("query") String query,
                             @Param("district") String district,
                             @Param("status") BeneficiaryStatus status,
                             Pageable pageable);

    /** Distinct districts used by the filter controls, sorted alphabetically. */
    @Query("select distinct b.district from Beneficiary b order by b.district asc")
    List<String> findDistinctDistricts();

    /**
     * Filtered beneficiary register used by reports and CSV export. All
     * arguments except the paging object are optional; pass an empty string for
     * text filters and {@code null} for enum/date filters.
     */
    @Query("""
            select b from Beneficiary b
            where (:query = ''
                   or lower(b.fullName) like lower(concat('%', :query, '%'))
                   or lower(b.beneficiaryCode) like lower(concat('%', :query, '%'))
                   or b.phone like concat('%', :query, '%'))
              and (:district = '' or lower(b.district) = lower(:district))
              and (:category is null or b.category = :category)
              and (:status is null or b.status = :status)
              and (:from is null or b.registeredAt >= :from)
              and (:to is null or b.registeredAt < :to)
            order by b.registeredAt desc, b.id desc
            """)
    Page<Beneficiary> searchReport(@Param("query") String query,
                                   @Param("district") String district,
                                   @Param("category") BeneficiaryCategory category,
                                   @Param("status") BeneficiaryStatus status,
                                   @Param("from") Instant from,
                                   @Param("to") Instant to,
                                   Pageable pageable);
}