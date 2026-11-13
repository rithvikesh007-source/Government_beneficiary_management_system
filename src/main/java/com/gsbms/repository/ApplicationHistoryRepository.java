package com.gsbms.repository;

import com.gsbms.entity.ApplicationHistory;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/** Append-only workflow timeline. Rows are inserted, never modified. */
@Repository
public interface ApplicationHistoryRepository extends JpaRepository<ApplicationHistory, Long> {

    @Query("""
            select h from ApplicationHistory h
            left join fetch h.actor
            where h.application.id = :applicationId
            order by h.createdAt asc, h.id asc
            """)
    List<ApplicationHistory> findTimeline(@Param("applicationId") Long applicationId);

    long countByApplicationId(Long applicationId);
}