package com.eventra.agent.llm;

import java.util.Map;
import java.util.Objects;

public record LlmTool(String name, String description, Map<String, Object> parameters) {

    public LlmTool {
        Objects.requireNonNull(name, "name must not be null");
        description = description == null ? "" : description;
        parameters = parameters == null ? Map.of() : Map.copyOf(parameters);
    }
}
