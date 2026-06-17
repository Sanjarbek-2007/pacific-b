package com.pacific.memory;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pacific.llm.EmbeddingService;
import com.pacific.llm.GeminiClient;
import com.pacific.llm.LlmDtos;
import com.pacific.profile.ProfileService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.*;

/**
 * The memory layer. On every user message (or any narrative text):
 *   1. Stores the raw text as an embedded NarrativeChunk for semantic recall.
 *   2. Runs an LLM extraction pass that produces structured facts.
 *   3. Persists facts AND merges relevant ones into the structured Profile.
 *
 * Search:
 *   - semanticRecall: find narrative chunks similar to a query.
 *   - recentFacts:    pull the latest atomic facts (used in prompts).
 */
@Service
public class MemoryService {

    private static final Logger log = LoggerFactory.getLogger(MemoryService.class);

    private final NarrativeChunkRepository chunks;
    private final FactRepository facts;
    private final EmbeddingService embeddings;
    private final GeminiClient gemini;
    private final ProfileService profiles;
    private final ObjectMapper mapper = new ObjectMapper();

    @Value("${pacific.memory.chunk-min-chars:80}")
    private int chunkMinChars;

    @Value("${pacific.memory.extraction-enabled:true}")
    private boolean extractionEnabled;

    public MemoryService(NarrativeChunkRepository chunks,
                         FactRepository facts,
                         EmbeddingService embeddings,
                         GeminiClient gemini,
                         ProfileService profiles) {
        this.chunks = chunks;
        this.facts = facts;
        this.embeddings = embeddings;
        this.gemini = gemini;
        this.profiles = profiles;
    }

    /**
     * Ingest a piece of narrative text. Runs synchronously: embed + store.
     * Fact extraction is async because it costs an LLM call.
     */
    @Transactional
    public NarrativeChunk ingest(UUID userId, String text, String source) {
        if (text == null || text.isBlank()) return null;
        NarrativeChunk c = new NarrativeChunk();
        c.setUserId(userId);
        c.setText(text);
        c.setSource(source == null ? "chat" : source);
        c = chunks.saveAndFlush(c);

        try {
            float[] vec = embeddings.embed(text);
            chunks.updateEmbedding(c.getId(), vec);
        } catch (Exception e) {
            log.warn("Embedding failed (chunk stored without vector): {}", e.getMessage());
        }

        if (extractionEnabled && text.length() >= chunkMinChars) {
            // fire-and-forget: extraction shouldn't block the chat response
            extractFactsAsync(userId, text);
        }
        return c;
    }

    @Async
    public void extractFactsAsync(UUID userId, String text) {
        try { extractFacts(userId, text); }
        catch (Exception e) { log.warn("Fact extraction failed: {}", e.getMessage()); }
    }

    /**
     * Calls Gemini to extract structured facts from a free-text utterance.
     * The response is a JSON array of {category, key, value, confidence}.
     */
    @Transactional
    public List<Fact> extractFacts(UUID userId, String text) {
        String systemInstruction = """
                You are a fact extractor for a personal life navigator app.
                From the user's utterance, extract atomic facts about THEM
                (their profile, family, goals, situation, preferences, achievements,
                health flags, life events).

                Return ONLY a JSON array of objects with this shape:
                  { "category": "profile|family|goal|event|preference|health|achievement",
                    "key": "snake_case_field",
                    "value": "short factual value",
                    "confidence": 0.0-1.0 }

                Profile-level keys you should standardize when applicable:
                  full_name, age, gender, country, region, city, occupation, job_status,
                  education_level, field_of_study, institution, gpa, income_bracket,
                  family_status, dependents, languages, goals, health_flags.

                If nothing factual is present, return [].
                Output JSON only, no prose.
                """;
        LlmDtos.ChatResult result = gemini.chat(
                List.of(LlmDtos.ChatMessage.user(text)),
                List.of(),
                systemInstruction,
                0.1
        );
        String raw = result.text() == null ? "[]" : result.text().trim();
        // strip code fences if model added them
        if (raw.startsWith("```")) {
            raw = raw.replaceAll("^```(?:json)?\\s*", "").replaceAll("\\s*```$", "");
        }
        List<Fact> saved = new ArrayList<>();
        Map<String, Object> profilePatch = new HashMap<>();
        try {
            JsonNode arr = mapper.readTree(raw);
            if (!arr.isArray()) return saved;
            for (JsonNode n : arr) {
                String category = n.path("category").asText("event");
                String key = n.path("key").asText(null);
                String value = n.path("value").asText(null);
                double confidence = n.path("confidence").asDouble(0.8);
                if (key == null || value == null) continue;

                Fact f = new Fact();
                f.setUserId(userId);
                f.setCategory(category);
                f.setKey(key);
                f.setValue(value);
                f.setConfidence(BigDecimal.valueOf(confidence));
                saved.add(facts.save(f));

                if ("profile".equals(category) || "family".equals(category) || "goal".equals(category)) {
                    profilePatch.put(key, value);
                }
            }
        } catch (Exception e) {
            log.warn("Could not parse fact extraction JSON: {} | raw={}", e.getMessage(), raw);
        }
        if (!profilePatch.isEmpty()) {
            profiles.mergeExtracted(userId, profilePatch);
        }
        return saved;
    }

    public List<NarrativeChunk> semanticRecall(UUID userId, String query, int topK) {
        try {
            float[] vec = embeddings.embed(query);
            return chunks.semanticSearch(userId, vec, topK);
        } catch (Exception e) {
            log.warn("Semantic recall failed: {}", e.getMessage());
            return List.of();
        }
    }

    public List<Fact> recentFacts(UUID userId, int limit) {
        return facts.findByUserIdOrderByExtractedAtDesc(userId).stream().limit(limit).toList();
    }
}
