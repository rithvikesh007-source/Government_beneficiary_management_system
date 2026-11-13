package com.gsbms.repository;

import com.gsbms.domain.enums.AuditAction;
import com.gsbms.entity.AuditEvent;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/** Append-only security and administration audit log. */
@Repository
public interface AuditEventRepository extends JpaRepository<AuditEvent, Long> {

    Page<AuditEvent> findAllByOrderByCreatedAtDesc(Pageable pageable);

    Page<AuditEvent> findByActionOrderByCreatedAtDesc(AuditAction action, Pageable pageable);

    Page<AuditEvent> findByActorUsernameContainingIgnoreCaseOrderByCreatedAtDesc(
            String actorUsername, Pageable pageable);

    Page<AuditEvent> findByEntityTypeAndEntityIdOrderByCreatedAtDesc(
            String entityType, String entityId, Pageable pageable);
}