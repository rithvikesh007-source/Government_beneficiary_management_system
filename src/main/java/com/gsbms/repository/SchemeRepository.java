package com.gsbms.repository;

import com.gsbms.domain.enums.SchemeStatus;
import com.gsbms.entity.Scheme;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/** Scheme catalogue. Rule and document sets are loaded explicitly. */
@Repository
public interface SchemeRepository extends JpaRepository<Scheme, Long> {

    Optional<Scheme> findBySchemeCode(String schemeCode);

    Optional<Scheme> findByNameIgnoreCase(String name);

    boolean existsBySchemeCodeIgnoreCase(String schemeCode);

    boolean existsByNameIgnoreCase(String name);

    long countByStatus(SchemeStatus status);

    List<Scheme> findByStatusOrderByNameAsc(SchemeStatus status);

    Page<Scheme> findAllByOrderByNameAsc(Pageable pageable);

    @Query("""
            select distinct s from Scheme s
            left join fetch s.eligibilityRules
            where s.id = :id
            """)
    Optional<Scheme> findWithEligibilityRulesById(@Param("id") Long id);

    @Query("""
            select distinct s from Scheme s
            left join fetch s.requiredDocuments
            where s.id = :id
            """)
    Optional<Scheme> findWithRequiredDocumentsById(@Param("id") Long id);
}