package com.eventra.agent;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "agent_approvals")
public class AgentApproval {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "event_id", nullable = false)
    private UUID eventId;

    @Column(name = "requested_by", nullable = false)
    private UUID requestedBy;

    @Column(nullable = false, length = 30)
    private String action;

    @Column(nullable = false, length = 20)
    private String status;

    @Column(name = "decided_by")
    private UUID decidedBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "decided_at")
    private Instant decidedAt;

    @Column(name = "executed_at")
    private Instant executedAt;

    @Column(name = "target_volunteer_id")
    private UUID targetVolunteerId;

    public AgentApproval() {
    }

    public AgentApproval(UUID eventId, UUID requestedBy, String action, String status, Instant createdAt) {
        this(eventId, requestedBy, action, status, createdAt, null);
    }

    public AgentApproval(UUID eventId, UUID requestedBy, String action, String status, Instant createdAt, UUID targetVolunteerId) {
        this.eventId = eventId;
        this.requestedBy = requestedBy;
        this.action = action;
        this.status = status;
        this.createdAt = createdAt;
        this.targetVolunteerId = targetVolunteerId;
    }

    public UUID getId() {
        return id;
    }

    public UUID getEventId() {
        return eventId;
    }

    public UUID getRequestedBy() {
        return requestedBy;
    }

    public String getAction() {
        return action;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public UUID getDecidedBy() {
        return decidedBy;
    }

    public void setDecidedBy(UUID decidedBy) {
        this.decidedBy = decidedBy;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getDecidedAt() {
        return decidedAt;
    }

    public void setDecidedAt(Instant decidedAt) {
        this.decidedAt = decidedAt;
    }

    public Instant getExecutedAt() {
        return executedAt;
    }

    public void setExecutedAt(Instant executedAt) {
        this.executedAt = executedAt;
    }

    public UUID getTargetVolunteerId() {
        return targetVolunteerId;
    }

    public void setTargetVolunteerId(UUID targetVolunteerId) {
        this.targetVolunteerId = targetVolunteerId;
    }
}
