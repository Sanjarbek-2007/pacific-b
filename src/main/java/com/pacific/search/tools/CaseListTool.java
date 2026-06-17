package com.pacific.search.tools;

import com.pacific.cases.CaseService;
import com.pacific.cases.UserCase;
import com.pacific.llm.LlmDtos;
import com.pacific.search.SearchTool;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Lists the user's open cases so the AI can connect the current message to ongoing problems. */
@Component
public class CaseListTool implements SearchTool {

    private final CaseService cases;

    public CaseListTool(CaseService cases) { this.cases = cases; }

    @Override public String name() { return "list_cases"; }

    @Override
    public LlmDtos.ToolDef declaration() {
        return new LlmDtos.ToolDef(
                name(),
                "List the user's open or recent cases (problems they are working on). " +
                        "Call this to check whether the current message relates to something ongoing.",
                Map.of(
                        "type", "object",
                        "properties", Map.of(
                                "open_only", Map.of("type", "boolean", "description", "Default true")
                        )
                ));
    }

    @Override
    public Object execute(UUID userId, Map<String, Object> args) {
        boolean openOnly = args.get("open_only") instanceof Boolean b ? b : true;
        List<UserCase> list = openOnly ? cases.open(userId) : cases.all(userId);
        return list.stream().map(c -> Map.of(
                "id", c.getId().toString(),
                "title", c.getTitle(),
                "category", c.getCategory(),
                "status", c.getStatus(),
                "description", c.getDescription() == null ? "" : c.getDescription(),
                "openedAt", c.getOpenedAt().toString(),
                "lastActivityAt", c.getLastActivityAt().toString()
        )).toList();
    }
}
