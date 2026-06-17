package com.pacific.ingestion;

import com.pacific.opportunity.Opportunity;
import com.pacific.opportunity.OpportunityService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;

/**
 * Runs a single OpportunitySource: fetch → dedupe → save (embedding computed in
 * OpportunityService.save) → record an IngestionRun row for observability.
 *
 * Dedup strategy: an opportunity is considered the same if it has the same
 * sourceId AND the same url (falling back to title when url is missing). On a
 * match we update the existing document instead of inserting a duplicate.
 */
@Service
public class IngestionService {

    private static final Logger log = LoggerFactory.getLogger(IngestionService.class);

    private final OpportunityService opportunities;
    private final IngestionRunRepository runs;
    private final MongoTemplate mongo;

    public IngestionService(OpportunityService opportunities,
                            IngestionRunRepository runs,
                            MongoTemplate mongo) {
        this.opportunities = opportunities;
        this.runs = runs;
        this.mongo = mongo;
    }

    public IngestionRun run(OpportunitySource source) {
        IngestionRun run = new IngestionRun();
        run.setSourceId(source.sourceId());
        run = runs.save(run);

        int added = 0, updated = 0, failed = 0;
        try {
            List<Opportunity> fetched = source.fetch();
            for (Opportunity o : fetched) {
                try {
                    Opportunity existing = findExisting(o);
                    if (existing != null) {
                        // update mutable fields, keep id + createdAt
                        existing.setTitle(o.getTitle());
                        existing.setDescription(o.getDescription());
                        existing.setDeadline(o.getDeadline());
                        existing.setType(o.getType() != null ? o.getType() : existing.getType());
                        if (o.getCountries() != null) existing.setCountries(o.getCountries());
                        if (o.getJobStatuses() != null) existing.setJobStatuses(o.getJobStatuses());
                        if (o.getTags() != null) existing.setTags(o.getTags());
                        existing.setEmbedding(null); // force re-embed on save since desc may have changed
                        opportunities.save(existing);
                        updated++;
                    } else {
                        opportunities.save(o);
                        added++;
                    }
                } catch (Exception e) {
                    failed++;
                    log.debug("Failed to persist item from {}: {}", source.sourceId(), e.getMessage());
                }
            }
            run.setStatus("SUCCESS");
        } catch (Exception e) {
            run.setStatus("FAILED");
            run.setError(e.getMessage());
            log.warn("Source {} failed: {}", source.sourceId(), e.getMessage());
        } finally {
            run.setItemsAdded(added);
            run.setItemsUpdated(updated);
            run.setItemsFailed(failed);
            run.setFinishedAt(Instant.now());
            runs.save(run);
        }
        log.info("Ingestion {} → added={}, updated={}, failed={}",
                source.sourceId(), added, updated, failed);
        return run;
    }

    private Opportunity findExisting(Opportunity o) {
        Criteria c = Criteria.where("sourceId").is(o.getSourceId());
        if (o.getUrl() != null && !o.getUrl().isBlank()) {
            c = c.and("url").is(o.getUrl());
        } else {
            c = c.and("title").is(o.getTitle());
        }
        return mongo.findOne(Query.query(c), Opportunity.class);
    }
}
