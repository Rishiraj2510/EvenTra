package com.eventra.agent.llm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

public class OllamaLlmClientTest {

    private HttpServer server;
    private int port;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final List<String> receivedRequests = new CopyOnWriteArrayList<>();
    private final AtomicInteger requestCount = new AtomicInteger();

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress(0), 0);
        port = server.getAddress().getPort();
        requestCount.set(0);
        receivedRequests.clear();
    }

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
        }
    }

    private OllamaLlmClient createClient(int timeoutSeconds) {
        LlmProperties props = new LlmProperties(
                "http://localhost:" + port,
                "qwen3:8b",
                8192,
                0,
                "30m",
                timeoutSeconds
        );
        return new OllamaLlmClient(props, RestClient.builder());
    }

    @Test
    void requestBodyHasOptionsAndToolsArray() throws Exception {
        server.createContext("/api/chat", exchange -> {
            requestCount.incrementAndGet();
            byte[] body = exchange.getRequestBody().readAllBytes();
            receivedRequests.add(new String(body, StandardCharsets.UTF_8));

            String responseJson = """
                    {
                      "message": {
                        "role": "assistant",
                        "content": "Hi there"
                      }
                    }
                    """;
            byte[] respBytes = responseJson.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, respBytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(respBytes);
            }
        });
        server.start();

        OllamaLlmClient client = createClient(10);
        List<LlmMessage> messages = List.of(LlmMessage.user("Hello"));
        List<LlmTool> tools = List.of(new LlmTool("generate_plan", "Generates plan", Map.of("type", "object")));

        LlmResponse resp = client.chat(messages, tools);
        assertEquals("Hi there", resp.content());
        assertEquals(1, requestCount.get());

        assertEquals(1, receivedRequests.size());
        JsonNode root = objectMapper.readTree(receivedRequests.get(0));

        assertFalse(root.get("stream").asBoolean());
        assertFalse(root.get("think").asBoolean());
        assertEquals("30m", root.get("keep_alive").asText());

        JsonNode options = root.get("options");
        assertNotNull(options);
        assertEquals(8192, options.get("num_ctx").asInt());
        assertEquals(0.0, options.get("temperature").asDouble());

        JsonNode toolsNode = root.get("tools");
        assertNotNull(toolsNode);
        assertTrue(toolsNode.isArray(), "tools MUST serialize as a JSON array");
        assertEquals(1, toolsNode.size());
        assertEquals("function", toolsNode.get(0).get("type").asText());
        assertEquals("generate_plan", toolsNode.get(0).get("function").get("name").asText());
    }

    @Test
    void parsesToolCallWithIntegerArgument() {
        server.createContext("/api/chat", exchange -> {
            requestCount.incrementAndGet();
            String responseJson = """
                    {
                      "message": {
                        "role": "assistant",
                        "content": "",
                        "tool_calls": [
                          {
                            "id": "call_123",
                            "function": {
                              "index": 0,
                              "name": "generate_plan",
                              "arguments": {
                                "eventId": 12
                              }
                            }
                          }
                        ]
                      }
                    }
                    """;
            byte[] respBytes = responseJson.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, respBytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(respBytes);
            }
        });
        server.start();

        OllamaLlmClient client = createClient(10);
        LlmResponse resp = client.chat(List.of(LlmMessage.user("Plan event")), List.of());

        assertTrue(resp.hasToolCalls());
        assertEquals(1, resp.toolCalls().size());
        LlmToolCall toolCall = resp.toolCalls().get(0);
        assertEquals("generate_plan", toolCall.name());

        Object eventId = toolCall.arguments().get("eventId");
        assertNotNull(eventId);
        assertInstanceOf(Number.class, eventId, "eventId should be parsed as a Number");
        assertEquals(12, ((Number) eventId).intValue());
        assertFalse(eventId instanceof String, "eventId must not be a String");
    }

    @Test
    void parsesPlainTextReply() {
        server.createContext("/api/chat", exchange -> {
            requestCount.incrementAndGet();
            String responseJson = """
                    {
                      "message": {
                        "role": "assistant",
                        "content": "Just text reply"
                      }
                    }
                    """;
            byte[] respBytes = responseJson.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, respBytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(respBytes);
            }
        });
        server.start();

        OllamaLlmClient client = createClient(10);
        LlmResponse resp = client.chat(List.of(LlmMessage.user("Hey")), List.of());

        assertEquals("Just text reply", resp.content());
        assertNotNull(resp.toolCalls());
        assertTrue(resp.toolCalls().isEmpty());
        assertFalse(resp.hasToolCalls());
    }

    @Test
    void serverErrorRetriesOnceThenThrows() {
        server.createContext("/api/chat", exchange -> {
            requestCount.incrementAndGet();
            byte[] respBytes = "Internal Server Error".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(500, respBytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(respBytes);
            }
        });
        server.start();

        OllamaLlmClient client = createClient(10);
        assertThrows(LlmUnavailableException.class, () -> client.chat(List.of(LlmMessage.user("test")), List.of()));
        assertEquals(2, requestCount.get(), "Must retry exactly once on 5xx error");
    }

    @Test
    void timeoutThrowsUnavailableWithoutRetry() {
        server.createContext("/api/chat", exchange -> {
            requestCount.incrementAndGet();
            try {
                Thread.sleep(2500);
            } catch (InterruptedException ignored) {
            }
            byte[] respBytes = "{}".getBytes(StandardCharsets.UTF_8);
            try {
                exchange.sendResponseHeaders(200, respBytes.length);
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(respBytes);
                }
            } catch (IOException ignored) {
            }
        });
        server.start();

        // 1 second timeout
        OllamaLlmClient client = createClient(1);
        assertThrows(LlmUnavailableException.class, () -> client.chat(List.of(LlmMessage.user("test")), List.of()));
        assertEquals(1, requestCount.get(), "Must NOT retry on timeout");
    }

    @Test
    void malformedJsonThrowsUnavailable() {
        server.createContext("/api/chat", exchange -> {
            requestCount.incrementAndGet();
            byte[] respBytes = "{ not valid json ...".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, respBytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(respBytes);
            }
        });
        server.start();

        OllamaLlmClient client = createClient(10);
        assertThrows(LlmUnavailableException.class, () -> client.chat(List.of(LlmMessage.user("test")), List.of()));
        assertEquals(1, requestCount.get(), "Must NOT retry on malformed JSON");
    }

    @Test
    void exceptionMessageIsFixed() {
        server.createContext("/api/chat", exchange -> {
            byte[] respBytes = "server error with secret token 12345".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(500, respBytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(respBytes);
            }
        });
        server.start();

        OllamaLlmClient client = createClient(10);
        LlmUnavailableException ex = assertThrows(LlmUnavailableException.class,
                () -> client.chat(List.of(LlmMessage.user("sensitive user message")), List.of()));

        assertEquals("Assistant unavailable", ex.getMessage());
        assertFalse(ex.getMessage().contains("http://"));
        assertFalse(ex.getMessage().contains("localhost"));
        assertFalse(ex.getMessage().contains("12345"));
        assertFalse(ex.getMessage().contains("sensitive user message"));
        assertNull(ex.getCause(), "No cause should be passed to super to avoid stack-trace body leak");
    }
}
