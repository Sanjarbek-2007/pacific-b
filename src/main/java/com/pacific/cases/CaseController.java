package com.pacific.cases;

import com.pacific.common.CurrentUser;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/cases")
public class CaseController {

    private final CaseService service;

    public CaseController(CaseService service) { this.service = service; }

    @GetMapping
    public List<UserCase> mine(@RequestParam(defaultValue = "false") boolean openOnly) {
        UUID uid = CurrentUser.id();
        return openOnly ? service.open(uid) : service.all(uid);
    }

    @PostMapping
    public UserCase open(@RequestBody Map<String, String> body) {
        return service.manualOpen(CurrentUser.id(),
                body.get("title"),
                body.getOrDefault("category", "other"),
                body.get("description"));
    }

    @PostMapping("/{id}/close")
    public UserCase close(@PathVariable UUID id, @RequestBody(required = false) Map<String, String> body) {
        return service.close(id, body == null ? null : body.get("resolution"));
    }
}
