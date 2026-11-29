package com.eventra.agent.llm;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "eventra.llm")
public record LlmProperties(
        @DefaultValue("http://localhost:11434") String baseUrl,
        @DefaultValue("qwen3:8b") String model,
        @DefaultValue("8192") int numCtx,
        @DefaultValue("0") double temperature,
        @DefaultValue("30m") String keepAlive,
        @DefaultValue("60") int timeoutSeconds
) {
}
