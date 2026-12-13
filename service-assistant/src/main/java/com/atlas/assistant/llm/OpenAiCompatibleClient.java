package com.atlas.assistant.llm;

import com.atlas.assistant.config.AssistantProperties;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * POST {base-url}/chat/completions with the JDK's HTTP client: no SDK, because Spring AI needs a newer
 * Spring Boot than the course's 3.0.2. Settings are read on every call, so a Nacos Config change (model,
 * base URL, timeout) applies to the next message.
 */
@Component
@RequiredArgsConstructor
public class OpenAiCompatibleClient implements LlmClient {

    private static final int MAX_ERROR_BODY = 300;

    private final AssistantProperties properties;
    private final ObjectMapper objectMapper;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();

    @Override
    public LlmReply complete(List<Map<String, Object>> messages, List<Map<String, Object>> tools) {
        AssistantProperties.Llm llm = properties.getLlm();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", llm.getModel());
        body.put("messages", messages);
        body.put("temperature", llm.getTemperature());
        if (!tools.isEmpty()) {
            body.put("tools", tools);
        }
        HttpRequest request = HttpRequest.newBuilder(URI.create(trimSlash(llm.getBaseUrl()) + "/chat/completions"))
                .timeout(Duration.ofSeconds(llm.getTimeoutSeconds()))
                .header("Authorization", "Bearer " + llm.getApiKey())
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json(body)))
                .build();
        HttpResponse<String> response;
        try {
            response = http.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw new LlmException("model not reachable: " + e.getClass().getSimpleName() + " " + e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new LlmException("interrupted", e);
        }
        if (response.statusCode() != 200) {
            String text = response.body() == null ? "" : response.body();
            throw new LlmException("model answered HTTP " + response.statusCode() + ": "
                    + text.substring(0, Math.min(text.length(), MAX_ERROR_BODY)));
        }
        return parse(response.body());
    }

    private LlmReply parse(String body) {
        JsonNode message;
        try {
            message = objectMapper.readTree(body).path("choices").path(0).path("message");
        } catch (JsonProcessingException e) {
            throw new LlmException("unreadable model answer", e);
        }
        if (message.isMissingNode()) {
            throw new LlmException("model answer without a message");
        }
        String content = message.path("content").isTextual() ? message.path("content").asText() : null;
        List<LlmReply.ToolCall> calls = new ArrayList<>();
        for (JsonNode call : message.path("tool_calls")) {
            calls.add(new LlmReply.ToolCall(call.path("id").asText(), call.path("function").path("name").asText(),
                    call.path("function").path("arguments").asText("{}")));
        }
        Map<String, Object> assistant = new LinkedHashMap<>();
        assistant.put("role", "assistant");
        assistant.put("content", content == null ? "" : content);
        if (!calls.isEmpty()) {
            assistant.put("tool_calls", objectMapper.convertValue(message.path("tool_calls"), List.class));
        }
        return new LlmReply(content, calls, assistant);
    }

    private String json(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new LlmException("cannot write the request", e);
        }
    }

    private static String trimSlash(String url) {
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }
}
