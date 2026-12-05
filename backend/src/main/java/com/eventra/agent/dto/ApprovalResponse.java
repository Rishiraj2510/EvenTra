package com.eventra.agent.dto;

import com.eventra.agent.AgentApproval;

import java.time.Instant;
import java.util.UUID;

public record ApprovalResponse(
        UUID id,
        UUID eventId,
        String action,
        String status,
        UUID requestedBy,
        UUID decidedBy,
        Instant createdAt,
        Instant decidedAt,
        Instant executedAt,
        UUID targetVolunteerId
) {
    public static ApprovalResponse from(AgentApproval approval) {
        return new ApprovalResponse(
                approval.getId(),
                approval.getEventId(),
                approval.getAction(),
                approval.getStatus(),
                approval.getRequestedBy(),
                approval.getDecidedBy(),
                approval.getCreatedAt(),
                approval.getDecidedAt(),
                approval.getExecutedAt(),
                approval.getTargetVolunteerId()
        );
    }
}
