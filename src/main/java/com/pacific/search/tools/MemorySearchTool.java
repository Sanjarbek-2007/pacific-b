package com.pacific.search.tools;

import com.pacific.llm.LlmDtos;
import com.pacific.memory.MemoryService;
import com.pacific.memory.NarrativeChunk;
import com.pacific.search.SearchTool;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Lets the AI search what the user has told us about themselves over time. */
@Component
public class MemorySearchTool implements SearchTool {

    private final MemoryService memory;
    public MemorySearchTool(MemoryService memory) { this.memory = memory; }

    @Override public String name() { return "search_memory"; }

    @Override
    public LlmDtos.ToolDef declaration() {
        return new LlmDtos.ToolDef(
                name(),
                "Search the user's narrative memory (what they have told you about their life, " +
                        "family, goals, situation). Use when you need context for the current message.",
                Map.of(
                        "type", "object",
                        "properties", Map.of(
                                "query", Map.of("type", "string", "description", "Semantic query"),
                                "top_k", Map.of("type", "integer", "description", "Max results, default 5")
                        ),
                        "required", List.of("query")
                ));
    }

    @Override
    public Object execute(UUID userId, Map<String, Object> args) {
        String q = String.valueOf(args.getOrDefault("query", ""));
        int k = args.get("top_k") instanceof Number ? ((Number) args.get("top_k")).intValue() : 5;
        List<NarrativeChunk> hits = memory.semanticRecall(userId, q, k);
        return hits.stream().map(c -> Map.of(
                "text", c.getText(),
                "source", c.getSource(),
                "createdAt", c.getCreatedAt().toString()
        )).toList();
    }
}
