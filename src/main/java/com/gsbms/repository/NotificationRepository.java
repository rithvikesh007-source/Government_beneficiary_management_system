package com.gsbms.repository;

import com.gsbms.entity.Notification;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/** In-app notifications, always scoped to a single recipient. */
@Repository
public interface NotificationRepository extends JpaRepository<Notification, Long> {

    Page<Notification> findByUserAccountIdOrderByCreatedAtDesc(Long userAccountId, Pageable pageable);

    Page<Notification> findByUserAccountIdAndReadFalseOrderByCreatedAtDesc(
            Long userAccountId, Pageable pageable);

    Optional<Notification> findByIdAndUserAccountId(Long id, Long userAccountId);

    List<Notification> findTop20ByUserAccountIdOrderByCreatedAtDesc(Long userAccountId);

    long countByUserAccountIdAndReadFalse(Long userAccountId);

    @Modifying
    @Query("""
            update Notification n
            set n.read = true, n.readAt = :readAt
            where n.userAccount.id = :userAccountId
              and n.read = false
            """)
    int markAllRead(@Param("userAccountId") Long userAccountId,
                    @Param("readAt") Instant readAt);
}