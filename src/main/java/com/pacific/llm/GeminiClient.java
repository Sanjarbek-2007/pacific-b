package com.pacific.llm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.*;

/**
 * Talks to the Google Generative Language API for Gemini chat + embeddings.
 *
 * Wire format reference:
 *   POST {base}/models/{model}:generateContent?key={apiKey}
 *   POST {base}/models/{model}:embedContent?key={apiKey}
 *
 * Token rotation: every request asks the pool for a key. On 429 the key is
 * cooled down and the request retried with the next key (up to N tries).
 */
@Component
public class GeminiClient {

    private static final Logger log = LoggerFactory.getLogger(GeminiClient.class);
    private static final int MAX_TRIES = 4;

    private final GeminiTokenPool pool;
    private final ObjectMapper mapper = new ObjectMapper();
    private final RestClient http;
    private final String baseUrl;
    private final String chatModel;
    private final String embeddingModel;

    public GeminiClient(GeminiTokenPool pool,
                        @Value("${pacific.gemini.base-url}") String baseUrl,
                        @Value("${pacific.gemini.chat-model}") String chatModel,
                        @Value("${pacific.gemini.embedding-model}") String embeddingModel,
                        @Value("${pacific.gemini.request-timeout-seconds:60}") int timeoutSeconds) {
        this.pool = pool;
        this.baseUrl = baseUrl;
        this.chatModel = chatModel;
        this.embeddingModel = embeddingModel;
        var factory = new org.springframework.http.client.SimpleClientHttpRequestFactory();
        factory.setReadTimeout(Duration.ofSeconds(timeoutSeconds));
        factory.setConnectTimeout(Duration.ofSeconds(15));
        this.http = RestClient.builder().requestFactory(factory).build();
    }

    // =====================================================================
    // CHAT
    // =====================================================================
    public LlmDtos.ChatResult chat(List<LlmDtos.ChatMessage> messages,
                                   List<LlmDtos.ToolDef> tools,
                                   String systemInstruction,
                                   Double temperature) {
        Map<String, Object> body = buildChatBody(messages, tools, systemInstruction, temperature);
        JsonNode resp = postWithRetry("/models/" + chatModel + ":generateContent", body);
        return parseChatResponse(resp);
    }

    public LlmDtos.ChatResult chat(List<LlmDtos.ChatMessage> messages, String systemInstruction) {
        return chat(messages, List.of(), systemInstruction, 0.5);
    }

    // =====================================================================
    // EMBEDDINGS
    // =====================================================================
    public float[] embed(String text) {
        Map<String, Object> body = Map.of(
                "model", "models/" + embeddingModel,
                "content", Map.of("parts", List.of(Map.of("text", text)))
        );
        JsonNode resp = postWithRetry("/models/" + embeddingModel + ":embedContent", body);
        JsonNode values = resp.path("embedding").path("values");
        float[] out = new float[values.size()];
        for (int i = 0; i < values.size(); i++) out[i] = (float) values.get(i).asDouble();
        return out;
    }

    // =====================================================================
    // Internal: HTTP + retry across keys
    // =====================================================================
    private JsonNode postWithRetry(String path, Map<String, Object> body) {
        if (!pool.hasKeys()) {
            throw new IllegalStateException("No Gemini keys configured (GEMINI_API_KEYS env var)");
        }
        Exception last = null;
        for (int attempt = 0; attempt < MAX_TRIES; attempt++) {
            String key = pool.acquire();
            try {
                String url = baseUrl + path + "?key=" + key;
                String responseBody = http.post()
                        .uri(url)
                        .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                        .body(body)
                        .retrieve()
                        .body(String.class);
                return mapper.readTree(responseBody);
            } catch (HttpClientErrorException.TooManyRequests e) {
                pool.markRateLimited(key);
                last = e;
                log.warn("Gemini 429 (attempt {}/{}). Rotating key.", attempt + 1, MAX_TRIES);
            } catch (HttpClientErrorException e) {
                // 4xx other than 429 → bad request, no point retrying
                log.error("Gemini client error {}: {}", e.getStatusCode(), e.getResponseBodyAsString());
                throw new RuntimeException("Gemini API error: " + e.getStatusCode() + " " + e.getResponseBodyAsString(), e);
            } catch (Exception e) {
                last = e;
                log.warn("Gemini call failed (attempt {}/{}): {}", attempt + 1, MAX_TRIES, e.getMessage());
            }
        }
        throw new RuntimeException("Gemini call failed after " + MAX_TRIES + " attempts", last);
    }

    private Map<String, Object> buildChatBody(List<LlmDtos.ChatMessage> messages,
                                              List<LlmDtos.ToolDef> tools,
                                              String systemInstruction,
                                              Double temperature) {
        // Convert messages to Gemini "contents" — Gemini uses role "user" and "model".
        List<Map<String, Object>> contents = new ArrayList<>();
        for (LlmDtos.ChatMessage m : messages) {
            String role = switch (m.role()) {
                case "assistant" -> "model";
                case "system" -> "user"; // we use systemInstruction separately
                default -> "user";
            };
            contents.add(Map.of(
                    "role", role,
                    "parts", List.of(Map.of("text", m.content()))
            ));
        }

        Map<String, Object> body = new HashMap<>();
        body.put("contents", contents);
        if (systemInstruction != null && !systemInstruction.isBlank()) {
            body.put("systemInstruction", Map.of("parts", List.of(Map.of("text", systemInstruction))));
        }
        Map<String, Object> genCfg = new HashMap<>();
        if (temperature != null) genCfg.put("temperature", temperature);
        body.put("generationConfig", genCfg);

        if (tools != null && !tools.isEmpty()) {
            List<Map<String, Object>> declarations = new ArrayList<>();
            for (LlmDtos.ToolDef td : tools) {
                Map<String, Object> decl = new HashMap<>();
                decl.put("name", td.name());
                decl.put("description", td.description());
                if (td.parametersJsonSchema() != null) {
                    decl.put("parameters", td.parametersJsonSchema());
                }
                declarations.add(decl);
            }
            body.put("tools", List.of(Map.of("functionDeclarations", declarations)));
        }
        return body;
    }

    private LlmDtos.ChatResult parseChatResponse(JsonNode resp) {
        JsonNode candidate = resp.path("candidates").path(0);
        String finishReason = candidate.path("finishReason").asText(null);
        JsonNode parts = candidate.path("content").path("parts");

        StringBuilder textBuf = new StringBuilder();
        List<LlmDtos.ToolCall> toolCalls = new ArrayList<>();
        for (JsonNode part : parts) {
            if (part.has("text")) {
                textBuf.append(part.get("text").asText());
            } else if (part.has("functionCall")) {
                JsonNode fc = part.get("functionCall");
                Map<String, Object> args = mapper.convertValue(fc.path("args"), Map.class);
                toolCalls.add(new LlmDtos.ToolCall(fc.path("name").asText(), args == null ? Map.of() : args));
            }
        }
        return new LlmDtos.ChatResult(
                textBuf.length() == 0 ? null : textBuf.toString(),
                toolCalls,
                finishReason
        );
    }
}
