package com.eventra.agent.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

public record ChatRequest(
        @NotNull(message = "Event ID is required") UUID eventId,
        @NotNull(message = "Messages list cannot be null") @Size(min = 1, max = 20, message = "messages size must be between 1 and 20") List<@Valid ChatMessage> messages
) {
}
