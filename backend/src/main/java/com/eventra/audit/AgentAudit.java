package com.eventra.audit;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "agent_audit")
public class AgentAudit {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "approval_id")
    private UUID approvalId;

    @Column(name = "event_id", nullable = false)
    private UUID eventId;

    @Column(name = "actor_id", nullable = false)
    private UUID actorId;

    @Column(name = "event_type", nullable = false, length = 30)
    private String eventType;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public AgentAudit() {
    }

    public AgentAudit(UUID approvalId, UUID eventId, UUID actorId, String eventType, Instant createdAt) {
        this.approvalId = approvalId;
        this.eventId = eventId;
        this.actorId = actorId;
        this.eventType = eventType;
        this.createdAt = createdAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getApprovalId() {
        return approvalId;
    }

    public UUID getEventId() {
        return eventId;
    }

    public UUID getActorId() {
        return actorId;
    }

    public String getEventType() {
        return eventType;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
