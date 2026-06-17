package com.pacific.search;

import com.pacific.llm.LlmDtos;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component
public class ToolRegistry {

    private final Map<String, SearchTool> byName = new HashMap<>();
    private final List<LlmDtos.ToolDef> declarations;

    public ToolRegistry(List<SearchTool> tools) {
        for (SearchTool t : tools) byName.put(t.name(), t);
        declarations = tools.stream().map(SearchTool::declaration).toList();
    }

    public List<LlmDtos.ToolDef> declarations() { return declarations; }

    public SearchTool get(String name) { return byName.get(name); }
}
