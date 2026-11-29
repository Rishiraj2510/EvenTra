package com.eventra.agent.llm;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

@Tag("ollama")
public class OllamaRealTest {

    @Test
    void chatWithRealOllamaIfRunning() {
        boolean ollamaRunning = false;
        try {
            HttpClient client = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(1))
                    .build();
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create("http://localhost:11434/api/tags"))
                    .timeout(Duration.ofSeconds(1))
                    .GET()
                    .build();
            HttpResponse<Void> resp = client.send(req, HttpResponse.BodyHandlers.discarding());
            ollamaRunning = (resp.statusCode() == 200);
        } catch (Exception ignored) {
            ollamaRunning = false;
        }

        Assumptions.assumeTrue(ollamaRunning, "Ollama is not running locally at http://localhost:11434");

        LlmProperties props = new LlmProperties(
                "http://localhost:11434",
                "qwen3:8b",
                8192,
                0,
                "30m",
                60
        );
        OllamaLlmClient client = new OllamaLlmClient(props, RestClient.builder());

        List<LlmMessage> messages = List.of(LlmMessage.user("Please plan an event for us."));
        List<LlmTool> tools = List.of(new LlmTool("generate_plan", "Generates plan", Map.of(
                "type", "object",
                "properties", Map.of("eventId", Map.of("type", "integer"))
        )));

        assertDoesNotThrow(() -> client.chat(messages, tools));
    }
}
