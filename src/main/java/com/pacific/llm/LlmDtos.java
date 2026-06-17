package com.pacific.llm;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;
import java.util.Map;

/**
 * Provider-agnostic LLM data shapes. Mapped to Gemini's wire format inside GeminiClient.
 */
public class LlmDtos {

    public record ChatMessage(String role, String content) {
        public static ChatMessage user(String text)      { return new ChatMessage("user", text); }
        public static ChatMessage assistant(String text) { return new ChatMessage("assistant", text); }
        public static ChatMessage system(String text)    { return new ChatMessage("system", text); }
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ToolDef(String name, String description, Map<String, Object> parametersJsonSchema) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ToolCall(String name, Map<String, Object> args) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ChatResult(
            String text,              // null if a tool was called instead
            List<ToolCall> toolCalls, // empty if model produced text
            String finishReason
    ) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record EmbeddingResult(float[] embedding) {}
}
