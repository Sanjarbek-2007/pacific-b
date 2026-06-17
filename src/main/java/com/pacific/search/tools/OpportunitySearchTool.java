package com.pacific.search.tools;

import com.pacific.llm.LlmDtos;
import com.pacific.opportunity.Opportunity;
import com.pacific.opportunity.OpportunityService;
import com.pacific.search.SearchTool;
import org.springframework.stereotype.Component;

import java.util.*;

/** Free-text search across the opportunity catalog. */
@Component
public class OpportunitySearchTool implements SearchTool {

    private final OpportunityService opportunities;

    public OpportunitySearchTool(OpportunityService opportunities) { this.opportunities = opportunities; }

    @Override public String name() { return "search_opportunities"; }

    @Override
    public LlmDtos.ToolDef declaration() {
        return new LlmDtos.ToolDef(
                name(),
                "Search the opportunity catalog (scholarships, subsidies, grants, programs, legal rights). " +
                        "Use when the user asks about possibilities or you want to suggest matches.",
                Map.of(
                        "type", "object",
                        "properties", Map.of(
                                "query", Map.of("type", "string", "description", "Keywords"),
                                "limit", Map.of("type", "integer", "description", "Max results, default 5")
                        ),
                        "required", List.of("query")
                ));
    }

    @Override
    public Object execute(UUID userId, Map<String, Object> args) {
        String q = String.valueOf(args.getOrDefault("query", ""));
        int n = args.get("limit") instanceof Number ? ((Number) args.get("limit")).intValue() : 5;
        List<Opportunity> hits = opportunities.textSearch(q, n);
        return hits.stream().map(o -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", o.getId());
            m.put("type", o.getType() == null ? "" : o.getType());
            m.put("title", o.getTitle() == null ? "" : o.getTitle());
            m.put("description", o.getDescription() == null ? "" : o.getDescription());
            m.put("deadline", o.getDeadline() == null ? null : o.getDeadline().toString());
            m.put("url", o.getUrl() == null ? "" : o.getUrl());
            return m;
        }).toList();
    }
}
