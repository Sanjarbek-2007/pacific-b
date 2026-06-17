package com.pacific.opportunity;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * MongoDB document representing one opportunity — a scholarship, subsidy,
 * grant, legal right, job program, deadline, etc.
 *
 * Schema is intentionally flexible because sources will vary enormously.
 *
 * Hard-filter fields are normalised here:
 *   countries, regions, ageMin/Max, jobStatuses, educationLevels, fieldsOfStudy,
 *   incomeMin/Max, familyStatuses, healthFlags, languages.
 *
 * Anything else goes into `extra`.
 *
 * `embedding` is the dense vector of the description, computed during ingestion,
 * cached here for fast matching without re-embedding.
 */
@Document(collection = "opportunities")
public class Opportunity {

    @Id
    private String id;

    @Indexed
    private String type;            // scholarship/subsidy/grant/job_program/legal_right/etc

    private String title;
    private String description;     // free-text, will be embedded
    private String url;

    @Indexed
    private String sourceId;        // which source produced this
    private String sourceName;

    private Instant deadline;
    private Instant publishedAt;

    // Hard-filter normalised criteria
    private List<String> countries;
    private List<String> regions;
    private Integer ageMin;
    private Integer ageMax;
    private List<String> jobStatuses;
    private List<String> educationLevels;
    private List<String> fieldsOfStudy;
    private Integer incomeMin;
    private Integer incomeMax;
    private List<String> familyStatuses;
    private List<String> healthFlags;
    private List<String> languages;
    private List<String> tags;

    // Cached embedding (768d) of the description for semantic match
    private float[] embedding;

    // Anything source-specific that didn't fit elsewhere
    private Map<String, Object> extra;

    private Instant createdAt = Instant.now();
    private Instant updatedAt = Instant.now();

    // getters/setters
    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getType() { return type; }
    public void setType(String type) { this.type = type; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getUrl() { return url; }
    public void setUrl(String url) { this.url = url; }
    public String getSourceId() { return sourceId; }
    public void setSourceId(String sourceId) { this.sourceId = sourceId; }
    public String getSourceName() { return sourceName; }
    public void setSourceName(String sourceName) { this.sourceName = sourceName; }
    public Instant getDeadline() { return deadline; }
    public void setDeadline(Instant deadline) { this.deadline = deadline; }
    public Instant getPublishedAt() { return publishedAt; }
    public void setPublishedAt(Instant publishedAt) { this.publishedAt = publishedAt; }
    public List<String> getCountries() { return countries; }
    public void setCountries(List<String> countries) { this.countries = countries; }
    public List<String> getRegions() { return regions; }
    public void setRegions(List<String> regions) { this.regions = regions; }
    public Integer getAgeMin() { return ageMin; }
    public void setAgeMin(Integer ageMin) { this.ageMin = ageMin; }
    public Integer getAgeMax() { return ageMax; }
    public void setAgeMax(Integer ageMax) { this.ageMax = ageMax; }
    public List<String> getJobStatuses() { return jobStatuses; }
    public void setJobStatuses(List<String> jobStatuses) { this.jobStatuses = jobStatuses; }
    public List<String> getEducationLevels() { return educationLevels; }
    public void setEducationLevels(List<String> educationLevels) { this.educationLevels = educationLevels; }
    public List<String> getFieldsOfStudy() { return fieldsOfStudy; }
    public void setFieldsOfStudy(List<String> fieldsOfStudy) { this.fieldsOfStudy = fieldsOfStudy; }
    public Integer getIncomeMin() { return incomeMin; }
    public void setIncomeMin(Integer incomeMin) { this.incomeMin = incomeMin; }
    public Integer getIncomeMax() { return incomeMax; }
    public void setIncomeMax(Integer incomeMax) { this.incomeMax = incomeMax; }
    public List<String> getFamilyStatuses() { return familyStatuses; }
    public void setFamilyStatuses(List<String> familyStatuses) { this.familyStatuses = familyStatuses; }
    public List<String> getHealthFlags() { return healthFlags; }
    public void setHealthFlags(List<String> healthFlags) { this.healthFlags = healthFlags; }
    public List<String> getLanguages() { return languages; }
    public void setLanguages(List<String> languages) { this.languages = languages; }
    public List<String> getTags() { return tags; }
    public void setTags(List<String> tags) { this.tags = tags; }
    public float[] getEmbedding() { return embedding; }
    public void setEmbedding(float[] embedding) { this.embedding = embedding; }
    public Map<String, Object> getExtra() { return extra; }
    public void setExtra(Map<String, Object> extra) { this.extra = extra; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
