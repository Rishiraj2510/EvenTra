package com.eventra.agent.llm;

import java.util.Map;
import java.util.Objects;

public record LlmToolCall(String name, Map<String, Object> arguments) {

    public LlmToolCall {
        Objects.requireNonNull(name, "name must not be null");
        arguments = arguments == null ? Map.of() : Map.copyOf(arguments);
    }
}
