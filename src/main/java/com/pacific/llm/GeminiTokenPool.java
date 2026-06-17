package com.pacific.llm;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Holds a pool of Gemini API keys. Round-robins through them and skips any
 * key currently in cooldown (after a 429). On exhaustion picks the
 * soonest-available key and waits.
 */
@Component
public class GeminiTokenPool {

    private static final Logger log = LoggerFactory.getLogger(GeminiTokenPool.class);

    @Value("${pacific.gemini.api-keys:}")
    private String rawKeys;

    @Value("${pacific.gemini.cooldown-seconds-on-429:60}")
    private int cooldownSeconds;

    private List<TokenState> tokens;
    private final AtomicInteger cursor = new AtomicInteger(0);

    @PostConstruct
    void init() {
        tokens = new ArrayList<>();
        if (rawKeys == null || rawKeys.isBlank()) {
            log.warn("No GEMINI_API_KEYS configured. LLM calls will fail until you set the env var.");
            return;
        }
        for (String k : rawKeys.split(",")) {
            String trimmed = k.trim();
            if (!trimmed.isEmpty()) tokens.add(new TokenState(trimmed));
        }
        log.info("Loaded {} Gemini API keys", tokens.size());
    }

    public boolean hasKeys() { return tokens != null && !tokens.isEmpty(); }

    /** Pick the next usable key (one not currently cooling down). */
    public String acquire() {
        if (tokens == null || tokens.isEmpty()) {
            throw new IllegalStateException("No Gemini keys configured");
        }
        Instant now = Instant.now();
        // try a full lap looking for a non-cooling key
        int n = tokens.size();
        for (int i = 0; i < n; i++) {
            TokenState t = tokens.get(Math.floorMod(cursor.getAndIncrement(), n));
            Instant cd = t.cooldownUntil.get();
            if (cd == null || cd.isBefore(now)) {
                return t.key;
            }
        }
        // all in cooldown — pick the one whose cooldown ends soonest
        TokenState soonest = tokens.stream()
                .min((a, b) -> a.cooldownUntil.get().compareTo(b.cooldownUntil.get()))
                .orElseThrow();
        long sleepMs = Math.max(0, soonest.cooldownUntil.get().toEpochMilli() - System.currentTimeMillis());
        log.warn("All Gemini keys cooling down. Waiting {} ms for next available.", sleepMs);
        try { Thread.sleep(sleepMs); } catch (InterruptedException ignored) { Thread.currentThread().interrupt(); }
        return soonest.key;
    }

    public void markRateLimited(String key) {
        for (TokenState t : tokens) {
            if (t.key.equals(key)) {
                t.cooldownUntil.set(Instant.now().plusSeconds(cooldownSeconds));
                log.warn("Key ...{} marked rate-limited, cooldown {}s",
                        key.substring(Math.max(0, key.length() - 6)), cooldownSeconds);
                return;
            }
        }
    }

    public int size() { return tokens == null ? 0 : tokens.size(); }

    private static class TokenState {
        final String key;
        final AtomicReference<Instant> cooldownUntil = new AtomicReference<>();
        TokenState(String key) { this.key = key; }
    }
}
