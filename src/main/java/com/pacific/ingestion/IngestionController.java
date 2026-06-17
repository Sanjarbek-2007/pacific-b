package com.pacific.ingestion;

import com.pacific.opportunity.Opportunity;
import com.pacific.opportunity.OpportunityService;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Admin-only ingestion controls. Mapped under /api/admin so SecurityConfig
 * requires ROLE_ADMIN.
 */
@RestController
@RequestMapping("/api/admin/ingestion")
public class IngestionController {

    private final List<OpportunitySource> sources;
    private final IngestionService ingestion;
    private final IngestionRunRepository runs;
    private final OpportunityService opportunities;

    public IngestionController(List<OpportunitySource> sources,
                              IngestionService ingestion,
                              IngestionRunRepository runs,
                              OpportunityService opportunities) {
        this.sources = sources;
        this.ingestion = ingestion;
        this.runs = runs;
        this.opportunities = opportunities;
    }

    /** List all registered sources. */
    @GetMapping("/sources")
    public List<Map<String, Object>> sources() {
        return sources.stream().map(s -> Map.<String, Object>of(
                "sourceId", s.sourceId(),
                "sourceName", s.sourceName(),
                "scheduled", s.scheduled(),
                "cron", s.cron()
        )).collect(Collectors.toList());
    }

    /** Trigger one source immediately by id. */
    @PostMapping("/run/{sourceId}")
    public IngestionRun run(@PathVariable String sourceId) {
        OpportunitySource source = sources.stream()
                .filter(s -> s.sourceId().equals(sourceId))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown source: " + sourceId));
        return ingestion.run(source);
    }

    /** Trigger every scheduled source now. */
    @PostMapping("/run-all")
    public List<IngestionRun> runAll() {
        return sources.stream().filter(OpportunitySource::scheduled)
                .map(ingestion::run).collect(Collectors.toList());
    }

    /** Recent run history. */
    @GetMapping("/runs")
    public List<IngestionRun> recentRuns() { return runs.findTop50ByOrderByStartedAtDesc(); }

    /** Manually add a single opportunity (the "ManualSource" path). */
    @PostMapping("/opportunities")
    public Opportunity addManual(@RequestBody Opportunity o) {
        o.setSourceId("manual.admin");
        o.setSourceName("Manual entry");
        return opportunities.save(o);
    }
}
