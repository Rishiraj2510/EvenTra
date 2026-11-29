package com.eventra.agent.llm;

import java.util.List;

public interface LlmClient {
    LlmResponse chat(List<LlmMessage> messages, List<LlmTool> tools);
}
