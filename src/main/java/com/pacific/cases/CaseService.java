package com.pacific.cases;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pacific.llm.GeminiClient;
import com.pacific.llm.LlmDtos;
import com.pacific.notification.NotificationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * Case lifecycle. On every user message:
 *   1. Classify whether it describes an unresolved problem.
 *   2. If yes and no open case in that category, open one.
 *   3. If yes and a matching open case exists, bump last_activity_at.
 *   4. If the message says the problem is RESOLVED, close it.
 *
 * Background scheduler nudges users about open cases that have gone quiet.
 */
@Service
public class CaseService {

    private static final Logger log = LoggerFactory.getLogger(CaseService.class);
    private static final long NUDGE_AFTER_DAYS = 4;

    private final CaseRepository repo;
    private final GeminiClient gemini;
    private final NotificationService notifications;
    private final ObjectMapper mapper = new ObjectMapper();

    public CaseService(CaseRepository repo, GeminiClient gemini, NotificationService notifications) {
        this.repo = repo;
        this.gemini = gemini;
        this.notifications = notifications;
    }

    public List<UserCase> open(UUID userId) {
        return repo.findByUserIdAndStatusOrderByLastActivityAtDesc(userId, "OPEN");
    }

    public List<UserCase> all(UUID userId) { return repo.findByUserIdOrderByLastActivityAtDesc(userId); }

    @Transactional
    public UserCase manualOpen(UUID userId, String title, String category, String description) {
        UserCase c = new UserCase();
        c.setUserId(userId);
        c.setTitle(title);
        c.setCategory(category == null ? "other" : category);
        c.setDescription(description);
        return repo.save(c);
    }

    @Transactional
    public UserCase close(UUID id, String resolution) {
        UserCase c = repo.findById(id).orElseThrow();
        c.setStatus("RESOLVED");
        c.setClosedAt(Instant.now());
        c.setResolution(resolution);
        return repo.save(c);
    }

    /**
     * Called from ConversationService for each user message. Side-effects only.
     */
    @Transactional
    public void analyzeMessage(UUID userId, String userMessage) {
        ClassifierResult r = classify(userMessage);
        if (r == null) return;

        List<UserCase> open = open(userId);

        if (r.resolved && r.category != null) {
            open.stream()
                .filter(c -> c.getCategory().equalsIgnoreCase(r.category))
                .findFirst()
                .ifPresent(c -> {
                    c.setStatus("RESOLVED");
                    c.setClosedAt(Instant.now());
                    c.setResolution(r.summary);
                    repo.save(c);
                });
            return;
        }

        if (r.openProblem && r.category != null) {
            Optional<UserCase> existing = open.stream()
                    .filter(c -> c.getCategory().equalsIgnoreCase(r.category))
                    .findFirst();
            if (existing.isPresent()) {
                UserCase c = existing.get();
                c.setLastActivityAt(Instant.now());
                if (r.summary != null) c.setDescription(r.summary);
                repo.save(c);
            } else {
                UserCase c = new UserCase();
                c.setUserId(userId);
                c.setCategory(r.category);
                c.setTitle(r.title == null ? r.category : r.title);
                c.setDescription(r.summary);
                repo.save(c);
            }
        }
    }

    private record ClassifierResult(boolean openProblem, boolean resolved,
                                    String category, String title, String summary) {}

    private ClassifierResult classify(String text) {
        String sys = """
                Classify the user's message. Output JSON only:
                {
                  "open_problem": true/false,         // does this describe an unresolved life issue?
                  "resolved": true/false,             // does this announce a previously-mentioned issue is resolved?
                  "category": "university|employment|legal|finance|health|family|housing|immigration|other",
                  "title": "short title",
                  "summary": "one sentence"
                }
                If neither, return open_problem=false, resolved=false.
                """;
        try {
            LlmDtos.ChatResult res = gemini.chat(
                    List.of(LlmDtos.ChatMessage.user(text)),
                    List.of(), sys, 0.1);
            String raw = res.text() == null ? "{}" : res.text().trim();
            if (raw.startsWith("```")) raw = raw.replaceAll("^```(?:json)?\\s*", "").replaceAll("\\s*```$", "");
            JsonNode n = mapper.readTree(raw);
            return new ClassifierResult(
                    n.path("open_problem").asBoolean(false),
                    n.path("resolved").asBoolean(false),
                    n.path("category").asText(null),
                    n.path("title").asText(null),
                    n.path("summary").asText(null));
        } catch (Exception e) {
            log.debug("Case classifier failed: {}", e.getMessage());
            return null;
        }
    }

    /** Nudge users about cases that have been quiet. */
    @Scheduled(cron = "0 0 10 * * *") // 10:00 daily
    public void nudgeStaleCases() {
        Instant threshold = Instant.now().minus(NUDGE_AFTER_DAYS, ChronoUnit.DAYS);
        repo.findAll().stream()
            .filter(c -> "OPEN".equals(c.getStatus()))
            .filter(c -> c.getLastActivityAt().isBefore(threshold))
            .filter(c -> c.getLastNudgedAt() == null || c.getLastNudgedAt().isBefore(threshold))
            .forEach(c -> {
                notifications.create(c.getUserId(), "case_nudge",
                        "Still working on: " + c.getTitle(),
                        "We haven't talked about this for a few days. Want to give an update?",
                        Map.of("caseId", c.getId().toString()));
                c.setLastNudgedAt(Instant.now());
                repo.save(c);
            });
    }
}
