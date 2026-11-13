package com.gsbms.repository;

import com.gsbms.domain.enums.ApplicationStatus;
import com.gsbms.entity.Application;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/**
 * Applications and the staff queues derived from their status and assignments.
 *
 * <p>Page queries fetch beneficiary and scheme eagerly because every list row
 * displays both; collection associations are never joined on paginated queries.</p>
 */
@Repository
public interface ApplicationRepository extends JpaRepository<Application, Long> {

    Optional<Application> findByApplicationNo(String applicationNo);

    boolean existsByApplicationNo(String applicationNo);

    /**
     * Duplicate guard used before creating an application. Only non-terminal
     * statuses count as live; the database additionally enforces this through
     * the generated {@code active_pair} column.
     */
    boolean existsByBeneficiaryIdAndSchemeIdAndStatusIn(
            Long beneficiaryId, Long schemeId, Collection<ApplicationStatus> statuses);

    @EntityGraph(attributePaths = {"beneficiary", "scheme"})
    @Query("select a from Application a where a.id = :id")
    Optional<Application> findDetailById(@Param("id") Long id);

    @EntityGraph(attributePaths = {"beneficiary", "scheme"})
    Page<Application> findByBeneficiaryIdOrderByCreatedAtDesc(Long beneficiaryId, Pageable pageable);

    List<Application> findByBeneficiaryIdOrderByCreatedAtDesc(Long beneficiaryId);

    long countByBeneficiaryId(Long beneficiaryId);

    long countByBeneficiaryIdAndStatus(Long beneficiaryId, ApplicationStatus status);

    long countByStatus(ApplicationStatus status);

    long countByStatusIn(Collection<ApplicationStatus> statuses);

    long countByCreatedAtGreaterThanEqual(Instant since);

    @EntityGraph(attributePaths = {"beneficiary", "scheme"})
    Page<Application> findByStatusOrderByCreatedAtDesc(ApplicationStatus status, Pageable pageable);

    @EntityGraph(attributePaths = {"beneficiary", "scheme"})
    Page<Application> findByStatusInOrderByCreatedAtDesc(
            Collection<ApplicationStatus> statuses, Pageable pageable);

    @EntityGraph(attributePaths = {"beneficiary", "scheme"})
    Page<Application> findByAssignedVerifierIdOrderByCreatedAtDesc(
            Long verifierId, Pageable pageable);

    @EntityGraph(attributePaths = {"beneficiary", "scheme"})
    Page<Application> findByAssignedVerifierIdAndStatusInOrderByCreatedAtDesc(
            Long verifierId, Collection<ApplicationStatus> statuses, Pageable pageable);

    @EntityGraph(attributePaths = {"beneficiary", "scheme"})
    Page<Application> findByStatusInAndAssignedVerifierIsNullOrderByCreatedAtDesc(
            Collection<ApplicationStatus> statuses, Pageable pageable);

    @EntityGraph(attributePaths = {"beneficiary", "scheme"})
    Page<Application> findByAssignedOfficerIdAndStatusInOrderByCreatedAtDesc(
            Long officerId, Collection<ApplicationStatus> statuses, Pageable pageable);

    @EntityGraph(attributePaths = {"beneficiary", "scheme"})
    Page<Application> findByStatusInAndAssignedOfficerIsNullOrderByCreatedAtDesc(
            Collection<ApplicationStatus> statuses, Pageable pageable);

    /** Dashboard aggregate: number of applications in each lifecycle state. */
    @Query("""
            select a.status as status, count(a) as total
            from Application a
            group by a.status
            """)
    List<StatusCount> countGroupedByStatus();

    /** Report aggregate: applications per scheme and state. */
    @Query("""
            select a.scheme.id as schemeId, a.scheme.name as schemeName,
                   a.status as status, count(a) as total
            from Application a
            group by a.scheme.id, a.scheme.name, a.status
            """)
    List<SchemeStatusCount> countGroupedBySchemeAndStatus();

    /** Projection for {@link #countGroupedByStatus()}. */
    interface StatusCount {
        ApplicationStatus getStatus();

        long getTotal();
    }

    /** Projection for {@link #countGroupedBySchemeAndStatus()}. */
    interface SchemeStatusCount {
        Long getSchemeId();

        String getSchemeName();

        ApplicationStatus getStatus();

        long getTotal();
    }
}