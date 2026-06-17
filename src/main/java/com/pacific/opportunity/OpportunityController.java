package com.pacific.opportunity;

import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/opportunities")
public class OpportunityController {

    private final OpportunityService service;

    public OpportunityController(OpportunityService service) { this.service = service; }

    @GetMapping("/{id}")
    public Opportunity get(@PathVariable String id) { return service.get(id); }

    @GetMapping
    public List<Opportunity> search(@RequestParam(required = false) String q,
                                    @RequestParam(defaultValue = "20") int limit) {
        if (q == null || q.isBlank()) return service.all();
        return service.textSearch(q, limit);
    }
}
