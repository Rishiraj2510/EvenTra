package com.eventra.agent.dto;

import java.util.List;

public record ChatResponse(
        String reply,
        List<String> toolsUsed
) {
}
