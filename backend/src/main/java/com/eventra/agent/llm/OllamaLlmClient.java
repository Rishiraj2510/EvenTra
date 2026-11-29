package com.eventra.agent.llm;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.io.IOException;
import java.net.ConnectException;
import java.net.http.HttpClient;
import java.net.http.HttpConnectTimeoutException;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeoutException;

public class OllamaLlmClient implements LlmClient {

    private static final Logger log = LoggerFactory.getLogger(OllamaLlmClient.class);

    private final RestClient restClient;
    private final LlmProperties properties;

    public OllamaLlmClient(LlmProperties properties, RestClient.Builder restClientBuilder) {
        this.properties = properties;

        Duration timeout = Duration.ofSeconds(properties.timeoutSeconds());
        HttpClient httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(timeout)
                .build();

        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(timeout);

        this.restClient = restClientBuilder
                .baseUrl(properties.baseUrl())
                .requestFactory(requestFactory)
                .build();
    }

    @Override
    public LlmResponse chat(List<LlmMessage> messages, List<LlmTool> tools) {
        OllamaChatRequest request = toWireRequest(messages, tools);

        long start = System.currentTimeMillis();
        try {
            return executeWithRetry(request);
        } finally {
            long elapsed = System.currentTimeMillis() - start;
            log.info("model={} elapsed_ms={}", properties.model(), elapsed);
        }
    }

    private LlmResponse executeWithRetry(OllamaChatRequest request) {
        try {
            return executeOnce(request);
        } catch (RetryableException e) {
            // Retry exactly once
            try {
                return executeOnce(request);
            } catch (Exception ex) {
                throw new LlmUnavailableException();
            }
        } catch (Exception e) {
            throw new LlmUnavailableException();
        }
    }

    private LlmResponse executeOnce(OllamaChatRequest request) {
        try {
            OllamaChatResponse response = restClient.post()
                    .uri("/api/chat")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(request)
                    .retrieve()
                    .body(OllamaChatResponse.class);

            if (response == null || response.message() == null) {
                throw new LlmUnavailableException();
            }

            return toDomainResponse(response);
        } catch (RestClientResponseException e) {
            if (e.getStatusCode().is5xxServerError()) {
                throw new RetryableException();
            }
            // 4xx or other HTTP error: do NOT retry
            throw new LlmUnavailableException();
        } catch (ResourceAccessException e) {
            // Check if it's a timeout (read timeout or connect timeout)
            if (isTimeout(e)) {
                // Do NOT retry timeouts
                throw new LlmUnavailableException();
            }
            if (isConnectionFailure(e)) {
                // Failed/refused connection: retryable
                throw new RetryableException();
            }
            throw new LlmUnavailableException();
        } catch (Exception e) {
            // Malformed JSON (HttpMessageConversionException, etc.) or other failures: do NOT retry
            throw new LlmUnavailableException();
        }
    }

    private boolean isTimeout(ResourceAccessException e) {
        Throwable cause = e.getCause();
        while (cause != null) {
            if (cause instanceof HttpTimeoutException
                    || cause instanceof HttpConnectTimeoutException
                    || cause instanceof TimeoutException
                    || (cause instanceof IOException && cause.getMessage() != null && cause.getMessage().toLowerCase().contains("timed out"))) {
                return true;
            }
            cause = cause.getCause();
        }
        return false;
    }

    private boolean isConnectionFailure(ResourceAccessException e) {
        Throwable cause = e.getCause();
        while (cause != null) {
            if (cause instanceof ConnectException
                    || (cause instanceof IOException && cause.getMessage() != null && (
                    cause.getMessage().toLowerCase().contains("connection refused")
                            || cause.getMessage().toLowerCase().contains("failed to connect")))) {
                return true;
            }
            cause = cause.getCause();
        }
        return false;
    }

    private static class RetryableException extends RuntimeException {
    }

    private OllamaChatRequest toWireRequest(List<LlmMessage> messages, List<LlmTool> tools) {
        List<OllamaMessage> wireMessages = new ArrayList<>();
        if (messages != null) {
            for (LlmMessage m : messages) {
                List<OllamaToolCall> wireCalls = null;
                if (!m.toolCalls().isEmpty()) {
                    wireCalls = new ArrayList<>();
                    for (LlmToolCall tc : m.toolCalls()) {
                        wireCalls.add(new OllamaToolCall(null, new OllamaFunctionCall(null, tc.name(), tc.arguments())));
                    }
                }
                wireMessages.add(new OllamaMessage(m.role(), m.content(), wireCalls));
            }
        }

        List<OllamaToolDefinition> wireTools = null;
        if (tools != null && !tools.isEmpty()) {
            wireTools = new ArrayList<>();
            for (LlmTool t : tools) {
                wireTools.add(new OllamaToolDefinition("function", new OllamaFunctionDefinition(t.name(), t.description(), t.parameters())));
            }
        }

        OllamaOptions options = new OllamaOptions(properties.numCtx(), properties.temperature());
        return new OllamaChatRequest(properties.model(), false, false, options, properties.keepAlive(), wireMessages, wireTools);
    }

    private LlmResponse toDomainResponse(OllamaChatResponse response) {
        OllamaResponseMessage msg = response.message();
        String content = msg.content() != null ? msg.content() : "";

        List<LlmToolCall> toolCalls = new ArrayList<>();
        if (msg.toolCalls() != null) {
            for (OllamaToolCall call : msg.toolCalls()) {
                if (call.function() != null) {
                    toolCalls.add(new LlmToolCall(
                            call.function().name(),
                            call.function().arguments() != null ? call.function().arguments() : Map.of()
                    ));
                }
            }
        }

        return new LlmResponse(content, toolCalls);
    }

    // --- Private wire records ---

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private record OllamaChatRequest(
            String model,
            boolean stream,
            boolean think,
            OllamaOptions options,
            @JsonProperty("keep_alive") String keepAlive,
            List<OllamaMessage> messages,
            List<OllamaToolDefinition> tools
    ) {}

    private record OllamaOptions(
            @JsonProperty("num_ctx") int numCtx,
            double temperature
    ) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private record OllamaMessage(
            String role,
            String content,
            @JsonProperty("tool_calls") List<OllamaToolCall> toolCalls
    ) {}

    private record OllamaToolDefinition(
            String type,
            OllamaFunctionDefinition function
    ) {}

    private record OllamaFunctionDefinition(
            String name,
            String description,
            Map<String, Object> parameters
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record OllamaChatResponse(
            OllamaResponseMessage message
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record OllamaResponseMessage(
            String role,
            String content,
            @JsonProperty("tool_calls") List<OllamaToolCall> toolCalls
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record OllamaToolCall(
            String id,
            OllamaFunctionCall function
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record OllamaFunctionCall(
            Integer index,
            String name,
            Map<String, Object> arguments
    ) {}
}
