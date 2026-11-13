package com.gsbms.entity;

import com.gsbms.domain.enums.ApplicationAction;
import com.gsbms.domain.enums.ApplicationStatus;
import com.gsbms.domain.enums.RoleCode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

/**
 * Append-only timeline of an application. Rows are never updated or deleted by
 * the application layer; they are the authoritative audit trail of the claim.
 */
@Entity
@Table(name = "application_history")
public class ApplicationHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "application_id", nullable = false)
    private Application application;

    @Enumerated(EnumType.STRING)
    @Column(name = "from_status", length = 30)
    private ApplicationStatus fromStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "to_status", nullable = false, length = 30)
    private ApplicationStatus toStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "action", nullable = false, length = 40)
    private ApplicationAction action;

    @Column(name = "remarks", length = 1000)
    private String remarks;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "actor_id")
    private UserAccount actor;

    @Enumerated(EnumType.STRING)
    @Column(name = "actor_role", length = 30)
    private RoleCode actorRole;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected ApplicationHistory() {
    }

    public ApplicationHistory(Application application, ApplicationStatus fromStatus,
                              ApplicationStatus toStatus, ApplicationAction action,
                              String remarks, UserAccount actor, RoleCode actorRole) {
        this(application, fromStatus, toStatus, action, remarks, actor, actorRole, null);
    }

    /**
     * Variant used when replaying historical events (demo seed data and test
     * fixtures) where the recorded time must not default to "now".
     */
    public ApplicationHistory(Application application, ApplicationStatus fromStatus,
                              ApplicationStatus toStatus, ApplicationAction action,
                              String remarks, UserAccount actor, RoleCode actorRole,
                              Instant createdAt) {
        this.application = application;
        this.fromStatus = fromStatus;
        this.toStatus = toStatus;
        this.action = action;
        this.remarks = remarks;
        this.actor = actor;
        this.actorRole = actorRole;
        this.createdAt = createdAt;
    }

    @PrePersist
    void assignTimestamp() {
        if (createdAt == null) {
            createdAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
        }
    }

    public Long getId() {
        return id;
    }

    public Application getApplication() {
        return application;
    }

    public ApplicationStatus getFromStatus() {
        return fromStatus;
    }

    public ApplicationStatus getToStatus() {
        return toStatus;
    }

    public ApplicationAction getAction() {
        return action;
    }

    public String getRemarks() {
        return remarks;
    }

    public UserAccount getActor() {
        return actor;
    }

    public RoleCode getActorRole() {
        return actorRole;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}