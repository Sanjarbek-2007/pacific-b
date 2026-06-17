package com.pacific.profile;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.HashMap;


@Entity
@Table(name = "profiles")
public class Profile {

    @Id
    @Column(name = "user_id")
    private UUID userId;

    @Column(name = "full_name")
    private String fullName;
    private Integer age;
    private String gender;
    private String country;
    private String region;
    private String city;
    private String occupation;
    @Column(name = "job_status")     private String jobStatus;
    @Column(name = "education_level") private String educationLevel;
    @Column(name = "field_of_study")  private String fieldOfStudy;
    private String institution;
    private BigDecimal gpa;
    @Column(name = "income_bracket") private String incomeBracket;
    @Column(name = "family_status")  private String familyStatus;
    private Integer dependents;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(columnDefinition = "text[]")
    private String[] languages;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(columnDefinition = "text[]")
    private String[] goals;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "health_flags", columnDefinition = "text[]")
    private String[] healthFlags;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private Map<String, Object> custom = new HashMap<>();

    @Column(name = "updated_at")
    private Instant updatedAt = Instant.now();

    @PreUpdate
    void onUpdate() { this.updatedAt = Instant.now(); }

    public UUID getUserId() { return userId; }
    public void setUserId(UUID userId) { this.userId = userId; }
    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }
    public Integer getAge() { return age; }
    public void setAge(Integer age) { this.age = age; }
    public String getGender() { return gender; }
    public void setGender(String gender) { this.gender = gender; }
    public String getCountry() { return country; }
    public void setCountry(String country) { this.country = country; }
    public String getRegion() { return region; }
    public void setRegion(String region) { this.region = region; }
    public String getCity() { return city; }
    public void setCity(String city) { this.city = city; }
    public String getOccupation() { return occupation; }
    public void setOccupation(String occupation) { this.occupation = occupation; }
    public String getJobStatus() { return jobStatus; }
    public void setJobStatus(String jobStatus) { this.jobStatus = jobStatus; }
    public String getEducationLevel() { return educationLevel; }
    public void setEducationLevel(String e) { this.educationLevel = e; }
    public String getFieldOfStudy() { return fieldOfStudy; }
    public void setFieldOfStudy(String f) { this.fieldOfStudy = f; }
    public String getInstitution() { return institution; }
    public void setInstitution(String institution) { this.institution = institution; }
    public BigDecimal getGpa() { return gpa; }
    public void setGpa(BigDecimal gpa) { this.gpa = gpa; }
    public String getIncomeBracket() { return incomeBracket; }
    public void setIncomeBracket(String i) { this.incomeBracket = i; }
    public String getFamilyStatus() { return familyStatus; }
    public void setFamilyStatus(String f) { this.familyStatus = f; }
    public Integer getDependents() { return dependents; }
    public void setDependents(Integer dependents) { this.dependents = dependents; }
    public String[] getLanguages() { return languages; }
    public void setLanguages(String[] languages) { this.languages = languages; }
    public String[] getGoals() { return goals; }
    public void setGoals(String[] goals) { this.goals = goals; }
    public String[] getHealthFlags() { return healthFlags; }
    public void setHealthFlags(String[] healthFlags) { this.healthFlags = healthFlags; }
    public Map<String, Object> getCustom() { return custom; }
    public void setCustom(Map<String, Object> custom) { this.custom = custom; }
    public Instant getUpdatedAt() { return updatedAt; }
}
