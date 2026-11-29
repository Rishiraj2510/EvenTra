package com.eventra.agent.llm;

import java.util.Collections;
import java.util.List;
import java.util.Objects;

public record LlmMessage(String role, String content, List<LlmToolCall> toolCalls) {

    public LlmMessage {
        Objects.requireNonNull(role, "role must not be null");
        content = content == null ? "" : content;
        toolCalls = toolCalls == null ? List.of() : List.copyOf(toolCalls);
    }

    public static LlmMessage system(String content) {
        return new LlmMessage("system", content, List.of());
    }

    public static LlmMessage user(String content) {
        return new LlmMessage("user", content, List.of());
    }

    public static LlmMessage assistant(String content) {
        return new LlmMessage("assistant", content, List.of());
    }

    public static LlmMessage assistantWithToolCalls(String content, List<LlmToolCall> toolCalls) {
        return new LlmMessage("assistant", content, toolCalls);
    }

    public static LlmMessage tool(String content) {
        return new LlmMessage("tool", content, List.of());
    }
}
