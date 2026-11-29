package com.eventra.agent.llm;

import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

public class FakeLlmClient implements LlmClient {

    private final Queue<LlmResponse> scriptedResponses = new ConcurrentLinkedQueue<>();
    private final List<RecordedCall> recordedCalls = new ArrayList<>();

    public record RecordedCall(List<LlmMessage> messages, List<LlmTool> tools) {}

    public FakeLlmClient() {
    }

    public FakeLlmClient(List<LlmResponse> responses) {
        if (responses != null) {
            scriptedResponses.addAll(responses);
        }
    }

    public void enqueueResponse(LlmResponse response) {
        scriptedResponses.add(response);
    }

    @Override
    public synchronized LlmResponse chat(List<LlmMessage> messages, List<LlmTool> tools) {
        LlmResponse next = scriptedResponses.poll();
        if (next == null) {
            throw new IllegalStateException("fake script exhausted");
        }
        recordedCalls.add(new RecordedCall(
                messages == null ? List.of() : List.copyOf(messages),
                tools == null ? List.of() : List.copyOf(tools)
        ));
        return next;
    }

    public synchronized List<RecordedCall> getRecordedCalls() {
        return List.copyOf(recordedCalls);
    }

    public synchronized void clear() {
        scriptedResponses.clear();
        recordedCalls.clear();
    }
}
