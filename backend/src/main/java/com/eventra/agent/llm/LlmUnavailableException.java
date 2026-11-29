package com.eventra.agent.llm;

public class LlmUnavailableException extends RuntimeException {

    public LlmUnavailableException() {
        super("Assistant unavailable");
    }
}
