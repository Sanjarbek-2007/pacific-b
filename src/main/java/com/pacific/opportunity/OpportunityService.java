package com.pacific.opportunity;

import com.pacific.llm.EmbeddingService;
import com.pacific.profile.Profile;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.*;

@Service
public class OpportunityService {

    private static final Logger log = LoggerFactory.getLogger(OpportunityService.class);

    private final OpportunityRepository repo;
    private final MongoTemplate mongo;
    private final EmbeddingService embeddings;

    public OpportunityService(OpportunityRepository repo,
                              MongoTemplate mongo,
                              EmbeddingService embeddings) {
        this.repo = repo;
        this.mongo = mongo;
        this.embeddings = embeddings;
    }

    public Opportunity save(Opportunity o) {
        if (o.getEmbedding() == null && o.getDescription() != null && !o.getDescription().isBlank()) {
            try {
                String input = (o.getTitle() == null ? "" : o.getTitle() + ". ") + o.getDescription();
                o.setEmbedding(embeddings.embed(input));
            } catch (Exception e) {
                log.warn("Failed to embed opportunity {}: {}", o.getTitle(), e.getMessage());
            }
        }
        o.setUpdatedAt(Instant.now());
        return repo.save(o);
    }

    public Opportunity get(String id) {
        return repo.findById(id).orElseThrow();
    }

    public List<Opportunity> all() { return repo.findAll(); }

    /**
     * Hard-filter candidates that this profile is potentially eligible for.
     * Returns up to `limit` candidates. The semantic re-rank happens in MatchingService.
     */
    public List<Opportunity> candidatesFor(Profile p, int limit) {
        Query q = new Query();
        List<Criteria> ands = new ArrayList<>();

        // Country filter (if user has country set, opportunity must allow it OR be global)
        if (p.getCountry() != null) {
            ands.add(new Criteria().orOperator(
                    Criteria.where("countries").in(p.getCountry()),
                    Criteria.where("countries").exists(false),
                    Criteria.where("countries").size(0)
            ));
        }
        // Age filter
        if (p.getAge() != null) {
            ands.add(new Criteria().orOperator(
                    Criteria.where("ageMin").lte(p.getAge()).and("ageMax").gte(p.getAge()),
                    Criteria.where("ageMin").exists(false).and("ageMax").exists(false)
            ));
        }
        // Job status
        if (p.getJobStatus() != null) {
            ands.add(new Criteria().orOperator(
                    Criteria.where("jobStatuses").in(p.getJobStatus()),
                    Criteria.where("jobStatuses").exists(false),
                    Criteria.where("jobStatuses").size(0)
            ));
        }
        // Deadline (skip expired)
        ands.add(new Criteria().orOperator(
                Criteria.where("deadline").gt(Instant.now()),
                Criteria.where("deadline").exists(false)
        ));

        if (!ands.isEmpty()) q.addCriteria(new Criteria().andOperator(ands.toArray(new Criteria[0])));
        q.limit(limit);
        return mongo.find(q, Opportunity.class);
    }

    /**
     * Free-text search across opportunities used by the agentic search tool.
     */
    public List<Opportunity> textSearch(String text, int limit) {
        Query q = new Query();
        q.addCriteria(new Criteria().orOperator(
                Criteria.where("title").regex(java.util.regex.Pattern.quote(text), "i"),
                Criteria.where("description").regex(java.util.regex.Pattern.quote(text), "i"),
                Criteria.where("tags").in(text)
        ));
        q.limit(limit);
        return mongo.find(q, Opportunity.class);
    }
}
