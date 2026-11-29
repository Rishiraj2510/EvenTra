package com.eventra.agent.llm;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

public class FakeLlmClientTest {

    @Test
    void returnsScriptedResponsesInOrderAndRecordsCalls() {
        LlmResponse resp1 = new LlmResponse("Hello", List.of());
        LlmResponse resp2 = new LlmResponse("", List.of(new LlmToolCall("toolA", Map.of("k", "v"))));

        FakeLlmClient client = new FakeLlmClient(List.of(resp1, resp2));

        List<LlmMessage> msgs1 = List.of(LlmMessage.user("Hi"));
        List<LlmTool> tools1 = List.of(new LlmTool("toolA", "desc", Map.of()));

        LlmResponse actual1 = client.chat(msgs1, tools1);
        assertEquals(resp1, actual1);

        List<LlmMessage> msgs2 = List.of(LlmMessage.user("Next"));
        LlmResponse actual2 = client.chat(msgs2, List.of());
        assertEquals(resp2, actual2);

        List<FakeLlmClient.RecordedCall> calls = client.getRecordedCalls();
        assertEquals(2, calls.size());
        assertEquals(msgs1, calls.get(0).messages());
        assertEquals(tools1, calls.get(0).tools());
        assertEquals(msgs2, calls.get(1).messages());
        assertTrue(calls.get(1).tools().isEmpty());
    }

    @Test
    void throwsWhenScriptExhausted() {
        FakeLlmClient client = new FakeLlmClient(List.of(new LlmResponse("only one", List.of())));
        client.chat(List.of(LlmMessage.user("1")), List.of());

        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> client.chat(List.of(LlmMessage.user("2")), List.of()));
        assertEquals("fake script exhausted", ex.getMessage());
    }
}
