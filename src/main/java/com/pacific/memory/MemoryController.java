package com.pacific.memory;

import com.pacific.common.CurrentUser;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/memory")
public class MemoryController {

    private final MemoryService memory;

    public MemoryController(MemoryService memory) { this.memory = memory; }

    @GetMapping("/facts")
    public List<Fact> facts() {
        return memory.recentFacts(CurrentUser.id(), 200);
    }

    @PostMapping("/ingest")
    public NarrativeChunk ingest(@RequestBody Map<String, String> body) {
        return memory.ingest(CurrentUser.id(), body.get("text"), body.getOrDefault("source", "manual"));
    }

    @GetMapping("/recall")
    public List<NarrativeChunk> recall(@RequestParam String q, @RequestParam(defaultValue = "5") int k) {
        return memory.semanticRecall(CurrentUser.id(), q, k);
    }
}
