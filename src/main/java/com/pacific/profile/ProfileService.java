package com.pacific.profile;

import com.pacific.common.ApiException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.lang.reflect.Field;
import java.util.Map;
import java.util.UUID;

/**
 * Manages the structured profile. Supports both explicit updates (from a form)
 * and partial merges from the LLM extraction pipeline.
 */
@Service
public class ProfileService {

    private final ProfileRepository repo;

    public ProfileService(ProfileRepository repo) { this.repo = repo; }

    public Profile get(UUID userId) {
        return repo.findById(userId)
                .orElseThrow(() -> ApiException.notFound("Profile"));
    }

    @Transactional
    public Profile update(UUID userId, Profile patch) {
        Profile p = repo.findById(userId).orElseGet(() -> {
            Profile np = new Profile();
            np.setUserId(userId);
            return np;
        });
        // simple non-null merge
        if (patch.getFullName() != null) p.setFullName(patch.getFullName());
        if (patch.getAge() != null) p.setAge(patch.getAge());
        if (patch.getGender() != null) p.setGender(patch.getGender());
        if (patch.getCountry() != null) p.setCountry(patch.getCountry());
        if (patch.getRegion() != null) p.setRegion(patch.getRegion());
        if (patch.getCity() != null) p.setCity(patch.getCity());
        if (patch.getOccupation() != null) p.setOccupation(patch.getOccupation());
        if (patch.getJobStatus() != null) p.setJobStatus(patch.getJobStatus());
        if (patch.getEducationLevel() != null) p.setEducationLevel(patch.getEducationLevel());
        if (patch.getFieldOfStudy() != null) p.setFieldOfStudy(patch.getFieldOfStudy());
        if (patch.getInstitution() != null) p.setInstitution(patch.getInstitution());
        if (patch.getGpa() != null) p.setGpa(patch.getGpa());
        if (patch.getIncomeBracket() != null) p.setIncomeBracket(patch.getIncomeBracket());
        if (patch.getFamilyStatus() != null) p.setFamilyStatus(patch.getFamilyStatus());
        if (patch.getDependents() != null) p.setDependents(patch.getDependents());
        if (patch.getLanguages() != null) p.setLanguages(patch.getLanguages());
        if (patch.getGoals() != null) p.setGoals(patch.getGoals());
        if (patch.getHealthFlags() != null) p.setHealthFlags(patch.getHealthFlags());
        if (patch.getCustom() != null) p.setCustom(patch.getCustom());
        return repo.save(p);
    }

    /**
     * Used by the memory extraction pipeline: applies extracted facts onto the profile
     * by reflecting on field names. Keys it doesn't know about go into custom.
     */
    @Transactional
    public void mergeExtracted(UUID userId, Map<String, Object> extracted) {
        Profile p = repo.findById(userId).orElseGet(() -> {
            Profile np = new Profile();
            np.setUserId(userId);
            return np;
        });
        Map<String, Object> custom = p.getCustom() == null ? new java.util.HashMap<>() : new java.util.HashMap<>(p.getCustom());
        for (Map.Entry<String, Object> e : extracted.entrySet()) {
            String key = e.getKey();
            Object val = e.getValue();
            if (val == null) continue;
            if (!trySetField(p, key, val)) {
                custom.put(key, val);
            }
        }
        if (!custom.isEmpty()) p.setCustom(custom);
        repo.save(p);
    }

    private boolean trySetField(Profile p, String snakeOrCamel, Object value) {
        String camel = toCamel(snakeOrCamel);
        for (Field f : Profile.class.getDeclaredFields()) {
            if (f.getName().equalsIgnoreCase(camel)) {
                try {
                    f.setAccessible(true);
                    Class<?> type = f.getType();
                    Object coerced = coerce(value, type);
                    if (coerced != null) f.set(p, coerced);
                    return true;
                } catch (Exception ignored) { return false; }
            }
        }
        return false;
    }

    private String toCamel(String s) {
        if (!s.contains("_")) return s;
        StringBuilder sb = new StringBuilder();
        boolean up = false;
        for (char c : s.toCharArray()) {
            if (c == '_') { up = true; continue; }
            sb.append(up ? Character.toUpperCase(c) : c);
            up = false;
        }
        return sb.toString();
    }

    private Object coerce(Object value, Class<?> type) {
        try {
            if (value == null) return null;
            if (type.isInstance(value)) return value;
            String s = String.valueOf(value);
            if (type == Integer.class || type == int.class) return Integer.parseInt(s);
            if (type == java.math.BigDecimal.class) return new java.math.BigDecimal(s);
            if (type == String.class) return s;
            if (type == String[].class) {
                if (value instanceof java.util.List<?> l) return l.stream().map(String::valueOf).toArray(String[]::new);
                return new String[]{ s };
            }
        } catch (Exception ignored) {}
        return null;
    }
}
