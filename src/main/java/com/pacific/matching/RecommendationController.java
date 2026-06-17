package com.pacific.matching;

import com.pacific.common.CurrentUser;
import com.pacific.opportunity.Opportunity;
import com.pacific.opportunity.OpportunityService;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/recommendations")
public class RecommendationController {

    private final RecommendationRepository repo;
    private final MatchingService matching;
    private final OpportunityService opportunities;

    public RecommendationController(RecommendationRepository repo,
                                    MatchingService matching,
                                    OpportunityService opportunities) {
        this.repo = repo;
        this.matching = matching;
        this.opportunities = opportunities;
    }

    @GetMapping
    public List<Map<String, Object>> mine() {
        UUID uid = CurrentUser.id();
        return repo.findByUserIdOrderBySurfacedAtDesc(uid).stream().map(r -> {
            Opportunity o = null;
            try { o = opportunities.get(r.getOpportunityId()); } catch (Exception ignored) {}
            java.util.Map<String, Object> m = new java.util.LinkedHashMap<>();
            m.put("id", r.getId());
            m.put("score", r.getScore());
            m.put("reasoning", r.getReasoning());
            m.put("status", r.getStatus());
            m.put("surfacedAt", r.getSurfacedAt());
            m.put("opportunity", o);
            return m;
        }).toList();
    }

    @PostMapping("/refresh")
    public List<Recommendation> refresh() { return matching.matchForUser(CurrentUser.id()); }

    @PatchMapping("/{id}/status")
    public Recommendation updateStatus(@org.springframework.web.bind.annotation.PathVariable UUID id,
                                       @RequestBody Map<String, String> body) {
        Recommendation r = repo.findById(id).orElseThrow();
        if (!r.getUserId().equals(CurrentUser.id())) throw new RuntimeException("forbidden");
        r.setStatus(body.getOrDefault("status", r.getStatus()));
        return repo.save(r);
    }
}
