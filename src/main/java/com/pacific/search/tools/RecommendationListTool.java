package com.pacific.search.tools;

import com.pacific.llm.LlmDtos;
import com.pacific.matching.Recommendation;
import com.pacific.matching.RecommendationRepository;
import com.pacific.opportunity.Opportunity;
import com.pacific.opportunity.OpportunityService;
import com.pacific.search.SearchTool;
import org.springframework.stereotype.Component;

import java.util.*;

/** Lists existing recommendations already surfaced to the user. */
@Component
public class RecommendationListTool implements SearchTool {

    private final RecommendationRepository repo;
    private final OpportunityService opportunities;

    public RecommendationListTool(RecommendationRepository repo, OpportunityService opportunities) {
        this.repo = repo;
        this.opportunities = opportunities;
    }

    @Override public String name() { return "list_recommendations"; }

    @Override
    public LlmDtos.ToolDef declaration() {
        return new LlmDtos.ToolDef(
                name(),
                "List opportunities already recommended to the user, with status (NEW/VIEWED/APPLIED/DISMISSED).",
                Map.of(
                        "type", "object",
                        "properties", Map.of(
                                "status", Map.of("type", "string", "description", "Filter by status")
                        )
                ));
    }

    @Override
    public Object execute(UUID userId, Map<String, Object> args) {
        String status = args.get("status") instanceof String s ? s : null;
        List<Recommendation> recs = status == null
                ? repo.findByUserIdOrderBySurfacedAtDesc(userId)
                : repo.findByUserIdAndStatus(userId, status);
        List<Map<String, Object>> out = new ArrayList<>();
        for (Recommendation r : recs) {
            Opportunity o = null;
            try { o = opportunities.get(r.getOpportunityId()); } catch (Exception ignored) {}
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", r.getId().toString());
            m.put("score", r.getScore() == null ? null : r.getScore().doubleValue());
            m.put("reasoning", r.getReasoning() == null ? "" : r.getReasoning());
            m.put("status", r.getStatus());
            m.put("title", o == null || o.getTitle() == null ? "" : o.getTitle());
            m.put("deadline", o == null || o.getDeadline() == null ? null : o.getDeadline().toString());
            out.add(m);
        }
        return out;
    }
}
