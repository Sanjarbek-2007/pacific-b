package com.pacific.search.tools;

import com.pacific.llm.LlmDtos;
import com.pacific.memory.Fact;
import com.pacific.memory.MemoryService;
import com.pacific.profile.Profile;
import com.pacific.profile.ProfileRepository;
import com.pacific.search.SearchTool;
import org.springframework.stereotype.Component;

import java.util.*;

/** Fetches the user's structured profile + recent atomic facts. */
@Component
public class ProfileLookupTool implements SearchTool {

    private final ProfileRepository profiles;
    private final MemoryService memory;

    public ProfileLookupTool(ProfileRepository profiles, MemoryService memory) {
        this.profiles = profiles;
        this.memory = memory;
    }

    @Override public String name() { return "get_profile"; }

    @Override
    public LlmDtos.ToolDef declaration() {
        return new LlmDtos.ToolDef(
                name(),
                "Get the user's structured profile (age, location, occupation, education, " +
                        "family, goals, etc.) and the most recent atomic facts extracted from " +
                        "their messages. Call this whenever you need user attributes.",
                Map.of(
                        "type", "object",
                        "properties", Map.of(
                                "include_facts", Map.of("type", "boolean", "description", "Whether to also include recent facts (default true)")
                        )
                ));
    }

    @Override
    public Object execute(UUID userId, Map<String, Object> args) {
        boolean includeFacts = args.get("include_facts") instanceof Boolean b ? b : true;
        Map<String, Object> out = new LinkedHashMap<>();
        Profile p = profiles.findById(userId).orElse(null);
        if (p != null) {
            out.put("fullName", p.getFullName());
            out.put("age", p.getAge());
            out.put("country", p.getCountry());
            out.put("city", p.getCity());
            out.put("occupation", p.getOccupation());
            out.put("jobStatus", p.getJobStatus());
            out.put("educationLevel", p.getEducationLevel());
            out.put("fieldOfStudy", p.getFieldOfStudy());
            out.put("institution", p.getInstitution());
            out.put("familyStatus", p.getFamilyStatus());
            out.put("dependents", p.getDependents());
            out.put("languages", p.getLanguages());
            out.put("goals", p.getGoals());
            out.put("healthFlags", p.getHealthFlags());
            out.put("custom", p.getCustom());
        }
        if (includeFacts) {
            List<Fact> facts = memory.recentFacts(userId, 30);
            out.put("recentFacts", facts.stream().map(f -> Map.of(
                    "category", f.getCategory(),
                    "key", f.getKey(),
                    "value", f.getValue()
            )).toList());
        }
        return out;
    }
}
