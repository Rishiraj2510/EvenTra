package com.eventra.agent.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ChatMessage(
        @NotBlank(message = "Role is required") String role,
        @NotBlank(message = "Content is required") @Size(max = 2000, message = "content size must be between 0 and 2000") String content
) {
}
