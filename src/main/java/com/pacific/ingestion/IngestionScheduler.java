package com.pacific.ingestion;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Polls every scheduled OpportunitySource on the configured cron.
 * All registered sources are auto-discovered by Spring and injected here.
 */
@Component
public class IngestionScheduler {

    private static final Logger log = LoggerFactory.getLogger(IngestionScheduler.class);

    private final List<OpportunitySource> sources;
    private final IngestionService ingestion;

    @Value("${pacific.ingestion.enabled:true}")
    private boolean enabled;

    public IngestionScheduler(List<OpportunitySource> sources, IngestionService ingestion) {
        this.sources = sources;
        this.ingestion = ingestion;
    }

    @Scheduled(cron = "${pacific.ingestion.cron}")
    public void runAll() {
        if (!enabled) return;
        log.info("Ingestion cycle starting: {} registered source(s)", sources.size());
        for (OpportunitySource s : sources) {
            if (!s.scheduled()) {
                log.debug("Skipping non-scheduled source {}", s.sourceId());
                continue;
            }
            try { ingestion.run(s); }
            catch (Exception e) { log.warn("Source {} crashed: {}", s.sourceId(), e.getMessage()); }
        }
        log.info("Ingestion cycle complete");
    }
}
