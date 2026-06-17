package com.pacific.matching;

import com.pacific.llm.EmbeddingService;
import com.pacific.llm.GeminiClient;
import com.pacific.llm.LlmDtos;
import com.pacific.memory.MemoryService;
import com.pacific.notification.NotificationService;
import com.pacific.opportunity.Opportunity;
import com.pacific.opportunity.OpportunityService;
import com.pacific.profile.Profile;
import com.pacific.profile.ProfileRepository;
import com.pacific.user.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import java.util.stream.Collectors;

/**
 * The matching engine.
 *
 *   Stage 1 — Hard filter (MongoDB query on normalised eligibility fields)
 *   Stage 2 — Semantic re-rank (cosine similarity between user-context embedding
 *             and cached opportunity embeddings)
 *   Stage 3 — LLM final pass: top N candidates handed to Gemini together with
 *             the user's profile/facts/recent narrative; model decides which
 *             really match and writes the reasoning text the user will see.
 */
@Service
public class MatchingService {

    private static final Logger log = LoggerFactory.getLogger(MatchingService.class);

    private final RecommendationRepository recRepo;
    private final OpportunityService opportunities;
    private final ProfileRepository profiles;
    private final UserRepository users;
    private final MemoryService memory;
    private final EmbeddingService embeddings;
    private final GeminiClient gemini;
    private final NotificationService notifications;

    @Value("${pacific.matching.top-k-semantic:50}") private int topKSemantic;
    @Value("${pacific.matching.top-k-final:10}")    private int topKFinal;
    @Value("${pacific.matching.min-score:0.55}")    private double minScore;

    public MatchingService(RecommendationRepository recRepo,
                           OpportunityService opportunities,
                           ProfileRepository profiles,
                           UserRepository users,
                           MemoryService memory,
                           EmbeddingService embeddings,
                           GeminiClient gemini,
                           NotificationService notifications) {
        this.recRepo = recRepo;
        this.opportunities = opportunities;
        this.profiles = profiles;
        this.users = users;
        this.memory = memory;
        this.embeddings = embeddings;
        this.gemini = gemini;
        this.notifications = notifications;
    }

    /** Run the full pipeline for a single user. Returns newly-created recommendations. */
    @Transactional
    public List<Recommendation> matchForUser(UUID userId) {
        Profile p = profiles.findById(userId).orElse(null);
        if (p == null) return List.of();

        // 1. Hard filter
        List<Opportunity> candidates = opportunities.candidatesFor(p, 500);
        if (candidates.isEmpty()) return List.of();

        // 2. Semantic re-rank
        String userContext = buildUserContext(p);
        float[] userVec;
        try { userVec = embeddings.embed(userContext); }
        catch (Exception e) { log.warn("Could not embed user context: {}", e.getMessage()); return List.of(); }

        List<Scored> scored = candidates.stream()
                .filter(o -> o.getEmbedding() != null)
                .map(o -> new Scored(o, cosine(userVec, o.getEmbedding())))
                .sorted(Comparator.comparingDouble((Scored s) -> s.score).reversed())
                .limit(topKSemantic)
                .toList();

        // 3. LLM final pass on top-K
        List<Scored> topK = scored.stream().limit(topKFinal).toList();
        Map<String, String> reasoningById = llmReason(p, topK);

        // 4. Persist
        List<Recommendation> out = new ArrayList<>();
        for (Scored s : topK) {
            if (s.score < minScore) continue;
            String reasoning = reasoningById.getOrDefault(s.opp.getId(), null);
            if (reasoning == null || reasoning.toLowerCase().startsWith("no match")) continue;

            Optional<Recommendation> existing = recRepo.findByUserIdAndOpportunityId(userId, s.opp.getId());
            Recommendation rec = existing.orElseGet(Recommendation::new);
            rec.setUserId(userId);
            rec.setOpportunityId(s.opp.getId());
            rec.setScore(BigDecimal.valueOf(s.score).setScale(3, RoundingMode.HALF_UP));
            rec.setReasoning(reasoning);
            if (existing.isEmpty()) {
                rec.setStatus("NEW");
                notifications.create(userId, "recommendation",
                        "New match: " + s.opp.getTitle(),
                        reasoning,
                        Map.of("opportunityId", s.opp.getId(), "score", s.score));
            }
            out.add(recRepo.save(rec));
        }
        return out;
    }

    private String buildUserContext(Profile p) {
        StringBuilder sb = new StringBuilder();
        sb.append("Profile: ");
        if (p.getAge() != null) sb.append("age ").append(p.getAge()).append("; ");
        if (p.getOccupation() != null) sb.append("occupation ").append(p.getOccupation()).append("; ");
        if (p.getJobStatus() != null) sb.append("job_status ").append(p.getJobStatus()).append("; ");
        if (p.getEducationLevel() != null) sb.append("education ").append(p.getEducationLevel()).append("; ");
        if (p.getFieldOfStudy() != null) sb.append("field ").append(p.getFieldOfStudy()).append("; ");
        if (p.getCountry() != null) sb.append("country ").append(p.getCountry()).append("; ");
        if (p.getCity() != null) sb.append("city ").append(p.getCity()).append("; ");
        if (p.getFamilyStatus() != null) sb.append("family ").append(p.getFamilyStatus()).append("; ");
        if (p.getGoals() != null) sb.append("goals ").append(String.join(", ", p.getGoals())).append("; ");
        // sprinkle in latest facts for richer match
        memory.recentFacts(p.getUserId(), 15).forEach(f ->
                sb.append(f.getKey()).append(": ").append(f.getValue()).append("; "));
        return sb.toString();
    }

    private Map<String, String> llmReason(Profile p, List<Scored> top) {
        if (top.isEmpty()) return Map.of();
        StringBuilder catalogSb = new StringBuilder();
        for (Scored s : top) {
            catalogSb.append("---\n");
            catalogSb.append("ID: ").append(s.opp.getId()).append("\n");
            catalogSb.append("TITLE: ").append(s.opp.getTitle()).append("\n");
            catalogSb.append("TYPE: ").append(s.opp.getType()).append("\n");
            if (s.opp.getDeadline() != null) catalogSb.append("DEADLINE: ").append(s.opp.getDeadline()).append("\n");
            catalogSb.append("DESC: ").append(truncate(s.opp.getDescription(), 600)).append("\n");
        }
        String sys = """
                You are Pacific's matching agent. For each opportunity below, decide whether
                this user really qualifies and would benefit. Return JSON:
                  { "<opportunity_id>": "<one-sentence personal reasoning OR the literal text 'no match'>" }
                Be honest. If the user clearly doesn't qualify, write 'no match'.
                Do not invent eligibility. Output JSON only.
                """;
        String userMsg = "USER CONTEXT:\n" + buildUserContext(p) + "\n\nOPPORTUNITIES:\n" + catalogSb;

        try {
            LlmDtos.ChatResult result = gemini.chat(
                    List.of(LlmDtos.ChatMessage.user(userMsg)),
                    List.of(),
                    sys,
                    0.2
            );
            String raw = result.text() == null ? "{}" : result.text().trim();
            if (raw.startsWith("```")) raw = raw.replaceAll("^```(?:json)?\\s*", "").replaceAll("\\s*```$", "");
            var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
            var node = mapper.readTree(raw);
            Map<String, String> out = new HashMap<>();
            node.fields().forEachRemaining(e -> out.put(e.getKey(), e.getValue().asText()));
            return out;
        } catch (Exception e) {
            log.warn("LLM reasoning step failed: {}", e.getMessage());
            return top.stream().collect(Collectors.toMap(
                    s -> s.opp.getId(),
                    s -> "Strong semantic match (score " + String.format("%.2f", s.score) + ")"));
        }
    }

    private static double cosine(float[] a, float[] b) {
        if (a == null || b == null || a.length != b.length) return 0;
        double dot = 0, na = 0, nb = 0;
        for (int i = 0; i < a.length; i++) { dot += a[i] * b[i]; na += a[i]*a[i]; nb += b[i]*b[i]; }
        if (na == 0 || nb == 0) return 0;
        return dot / (Math.sqrt(na) * Math.sqrt(nb));
    }

    private static String truncate(String s, int n) {
        if (s == null) return "";
        return s.length() <= n ? s : s.substring(0, n) + "...";
    }

    private record Scored(Opportunity opp, double score) {}

    // -------------------------------------------------------------
    // Scheduled batch — runs across all users
    // -------------------------------------------------------------
    @Scheduled(cron = "${pacific.matching.nightly-cron}")
    public void nightlyMatch() {
        log.info("Nightly matching pass starting");
        users.findAll().forEach(u -> {
            try { matchForUser(u.getId()); }
            catch (Exception e) { log.warn("Match failed for {}: {}", u.getId(), e.getMessage()); }
        });
        log.info("Nightly matching pass complete");
    }
}
