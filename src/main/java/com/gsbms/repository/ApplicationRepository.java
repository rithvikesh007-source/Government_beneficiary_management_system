package com.gsbms.repository;

import com.gsbms.domain.enums.ApplicationStatus;
import com.gsbms.domain.enums.EligibilityResult;
import com.gsbms.entity.Application;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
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

    long countByApplicationNoStartingWith(String prefix);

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

    /** Detail fetch for the workflow views, including both stage assignees. */
    @EntityGraph(attributePaths = {"beneficiary", "scheme", "assignedVerifier",
            "assignedOfficer", "decidedBy"})
    @Query("select a from Application a where a.id = :id")
    Optional<Application> findWorkflowDetailById(@Param("id") Long id);

    /**
     * Serialises disbursement writes for one application. The row lock makes
     * the next instalment number and the cumulative amount checks safe when two
     * disbursement officers act at the same time.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Application a where a.id = :id")
    Optional<Application> findForUpdateById(@Param("id") Long id);

    /**
     * Duplicate guard that can exclude the row being edited. Only non-terminal
     * statuses count as live; the database generated column enforces the same
     * rule as defence in depth.
     */
    @Query("""
            select count(a) > 0 from Application a
            where a.beneficiary.id = :beneficiaryId
              and a.scheme.id = :schemeId
              and a.status in :statuses
              and (:excludeId is null or a.id <> :excludeId)
            """)
    boolean existsLiveDuplicate(@Param("beneficiaryId") Long beneficiaryId,
                                @Param("schemeId") Long schemeId,
                                @Param("statuses") Collection<ApplicationStatus> statuses,
                                @Param("excludeId") Long excludeId);

    @EntityGraph(attributePaths = {"beneficiary", "scheme"})
    Page<Application> findByBeneficiaryIdOrderByCreatedAtDesc(Long beneficiaryId, Pageable pageable);

    List<Application> findByBeneficiaryIdOrderByCreatedAtDesc(Long beneficiaryId);

    long countByBeneficiaryId(Long beneficiaryId);

    long countByBeneficiaryIdAndStatus(Long beneficiaryId, ApplicationStatus status);

    long countByStatus(ApplicationStatus status);

    long countByStatusIn(Collection<ApplicationStatus> statuses);

    long countByCreatedAtGreaterThanEqual(Instant since);

    /** Scoped beneficiary reads: the verifier must be assigned an application. */
    boolean existsByBeneficiaryIdAndAssignedVerifierId(Long beneficiaryId, Long verifierId);

    /** Scoped beneficiary reads: the scheme officer must be assigned an application. */
    boolean existsByBeneficiaryIdAndAssignedOfficerId(Long beneficiaryId, Long officerId);

    /** Scoped beneficiary reads: disbursement staff see applicants already approved. */
    boolean existsByBeneficiaryIdAndStatusIn(
            Long beneficiaryId, Collection<ApplicationStatus> statuses);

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

    /** Administrator, DEO and report-officer directory search. */
    @EntityGraph(attributePaths = {"beneficiary", "scheme", "assignedVerifier", "assignedOfficer"})
    @Query("""
            select a from Application a
            join a.beneficiary b
            join a.scheme s
            where (:status is null or a.status = :status)
              and (:query = ''
                   or lower(a.applicationNo) like lower(concat('%', :query, '%'))
                   or lower(b.fullName) like lower(concat('%', :query, '%'))
                   or lower(b.beneficiaryCode) like lower(concat('%', :query, '%'))
                   or lower(s.name) like lower(concat('%', :query, '%'))
                   or lower(s.schemeCode) like lower(concat('%', :query, '%')))
            order by a.createdAt desc
            """)
    Page<Application> searchAll(@Param("query") String query,
                                @Param("status") ApplicationStatus status,
                                Pageable pageable);

    /** Beneficiary self-service list; only the linked applicant's rows. */
    @EntityGraph(attributePaths = {"beneficiary", "scheme", "assignedVerifier", "assignedOfficer"})
    @Query("""
            select a from Application a
            join a.beneficiary b
            join a.scheme s
            where b.id = :beneficiaryId
              and (:status is null or a.status = :status)
              and (:query = ''
                   or lower(a.applicationNo) like lower(concat('%', :query, '%'))
                   or lower(s.name) like lower(concat('%', :query, '%'))
                   or lower(s.schemeCode) like lower(concat('%', :query, '%')))
            order by a.createdAt desc
            """)
    Page<Application> searchByBeneficiary(@Param("beneficiaryId") Long beneficiaryId,
                                          @Param("query") String query,
                                          @Param("status") ApplicationStatus status,
                                          Pageable pageable);

    /** Verifier queue: own assignments plus unclaimed submitted applications. */
    @EntityGraph(attributePaths = {"beneficiary", "scheme", "assignedVerifier", "assignedOfficer"})
    @Query("""
            select a from Application a
            join a.beneficiary b
            join a.scheme s
            where (a.assignedVerifier.id = :staffId
                   or (a.assignedVerifier is null and a.status = :queueStatus))
              and (:status is null or a.status = :status)
              and (:query = ''
                   or lower(a.applicationNo) like lower(concat('%', :query, '%'))
                   or lower(b.fullName) like lower(concat('%', :query, '%'))
                   or lower(b.beneficiaryCode) like lower(concat('%', :query, '%'))
                   or lower(s.name) like lower(concat('%', :query, '%')))
            order by a.createdAt desc
            """)
    Page<Application> searchVerifierQueue(@Param("staffId") Long staffId,
                                          @Param("queueStatus") ApplicationStatus queueStatus,
                                          @Param("query") String query,
                                          @Param("status") ApplicationStatus status,
                                          Pageable pageable);

    /** Scheme officer queue: own review assignments plus unclaimed verified rows. */
    @EntityGraph(attributePaths = {"beneficiary", "scheme", "assignedVerifier", "assignedOfficer"})
    @Query("""
            select a from Application a
            join a.beneficiary b
            join a.scheme s
            where (a.assignedOfficer.id = :staffId
                   or (a.assignedOfficer is null and a.status = :queueStatus))
              and (:status is null or a.status = :status)
              and (:query = ''
                   or lower(a.applicationNo) like lower(concat('%', :query, '%'))
                   or lower(b.fullName) like lower(concat('%', :query, '%'))
                   or lower(b.beneficiaryCode) like lower(concat('%', :query, '%'))
                   or lower(s.name) like lower(concat('%', :query, '%')))
            order by a.createdAt desc
            """)
    Page<Application> searchOfficerQueue(@Param("staffId") Long staffId,
                                         @Param("queueStatus") ApplicationStatus queueStatus,
                                         @Param("query") String query,
                                         @Param("status") ApplicationStatus status,
                                         Pageable pageable);

    /** Disbursement staff see only approved and later lifecycle states. */
    @EntityGraph(attributePaths = {"beneficiary", "scheme", "assignedVerifier", "assignedOfficer"})
    @Query("""
            select a from Application a
            join a.beneficiary b
            join a.scheme s
            where a.status in :statuses
              and (:status is null or a.status = :status)
              and (:query = ''
                   or lower(a.applicationNo) like lower(concat('%', :query, '%'))
                   or lower(b.fullName) like lower(concat('%', :query, '%'))
                   or lower(b.beneficiaryCode) like lower(concat('%', :query, '%'))
                   or lower(s.name) like lower(concat('%', :query, '%')))
            order by a.createdAt desc
            """)
    Page<Application> searchDisbursement(@Param("statuses") Collection<ApplicationStatus> statuses,
                                         @Param("query") String query,
                                         @Param("status") ApplicationStatus status,
                                         Pageable pageable);

    /** Dashboard aggregate: number of applications in each lifecycle state. */
    @Query("""
            select a.status as status, count(a) as total
            from Application a
            group by a.status
            """)
    List<StatusCount> countGroupedByStatus();

    /**
     * Filtered application register. {@code scope} is one of {@code ALL},
     * {@code VERIFIER}, {@code OFFICER} or {@code DISBURSEMENT}; the service
     * derives it from the caller's role so a staff member cannot widen their
     * own view by changing a query parameter.
     */
    @EntityGraph(attributePaths = {"beneficiary", "scheme", "assignedVerifier", "assignedOfficer"})
    @Query("""
            select a from Application a
            join a.beneficiary b
            join a.scheme s
            where (:query = ''
                   or lower(a.applicationNo) like lower(concat('%', :query, '%'))
                   or lower(b.fullName) like lower(concat('%', :query, '%'))
                   or lower(b.beneficiaryCode) like lower(concat('%', :query, '%'))
                   or lower(s.name) like lower(concat('%', :query, '%'))
                   or lower(s.schemeCode) like lower(concat('%', :query, '%')))
              and (:status is null or a.status = :status)
              and (:schemeId is null or s.id = :schemeId)
              and (:eligibility is null or a.eligibilityResult = :eligibility)
              and (:from is null or a.createdAt >= :from)
              and (:to is null or a.createdAt < :to)
              and (
                    :scope = 'ALL'
                    or (:scope = 'VERIFIER'
                        and (a.assignedVerifier.id = :staffId
                             or (a.assignedVerifier is null and a.status in :verifierQueue)))
                    or (:scope = 'OFFICER'
                        and (a.assignedOfficer.id = :staffId
                             or (a.assignedOfficer is null and a.status in :officerQueue)))
                    or (:scope = 'DISBURSEMENT' and a.status in :disbursementQueue)
              )
            order by a.createdAt desc
            """)
    Page<Application> searchReport(@Param("query") String query,
                                   @Param("status") ApplicationStatus status,
                                   @Param("schemeId") Long schemeId,
                                   @Param("eligibility") EligibilityResult eligibility,
                                   @Param("from") Instant from,
                                   @Param("to") Instant to,
                                   @Param("scope") String scope,
                                   @Param("staffId") Long staffId,
                                   @Param("verifierQueue") Collection<ApplicationStatus> verifierQueue,
                                   @Param("officerQueue") Collection<ApplicationStatus> officerQueue,
                                   @Param("disbursementQueue") Collection<ApplicationStatus> disbursementQueue,
                                   Pageable pageable);

    long countByBeneficiaryIdAndStatusIn(Long beneficiaryId,
                                         Collection<ApplicationStatus> statuses);

    long countByAssignedVerifierIdAndStatusIn(Long verifierId,
                                              Collection<ApplicationStatus> statuses);

    long countByStatusInAndAssignedVerifierIsNull(Collection<ApplicationStatus> statuses);

    long countByAssignedOfficerIdAndStatusIn(Long officerId,
                                             Collection<ApplicationStatus> statuses);

    long countByStatusInAndAssignedOfficerIsNull(Collection<ApplicationStatus> statuses);

    /** Scheme report: application totals per scheme within an optional date range. */
    @Query("""
            select a.scheme.id as schemeId,
                   count(a) as total,
                   sum(case when a.status in :approvedStatuses then 1 else 0 end) as approved,
                   sum(case when a.status = :disbursedStatus then 1 else 0 end) as disbursed
            from Application a
            where (:from is null or a.createdAt >= :from)
              and (:to is null or a.createdAt < :to)
            group by a.scheme.id
            """)
    List<SchemeTotals> schemeTotals(
            @Param("approvedStatuses") Collection<ApplicationStatus> approvedStatuses,
            @Param("disbursedStatus") ApplicationStatus disbursedStatus,
            @Param("from") Instant from,
            @Param("to") Instant to);

    /** Projection for {@link #schemeTotals}. */
    interface SchemeTotals {
        Long getSchemeId();

        long getTotal();

        Long getApproved();

        Long getDisbursed();
    }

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