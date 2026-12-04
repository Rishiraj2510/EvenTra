package com.eventra.agent.dto;

import com.eventra.audit.AgentAudit;

import java.time.Instant;
import java.util.UUID;

public record AuditResponse(
        UUID id,
        UUID approvalId,
        UUID eventId,
        UUID actorId,
        String eventType,
        Instant createdAt
) {
    public static AuditResponse from(AgentAudit audit) {
        return new AuditResponse(
                audit.getId(),
                audit.getApprovalId(),
                audit.getEventId(),
                audit.getActorId(),
                audit.getEventType(),
                audit.getCreatedAt()
        );
    }
}
