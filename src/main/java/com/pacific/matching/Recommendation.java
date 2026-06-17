package com.pacific.matching;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "recommendations",
        uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "opportunity_id"}))
public class Recommendation {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "opportunity_id", nullable = false)
    private String opportunityId;

    private BigDecimal score;

    @Column(columnDefinition = "TEXT")
    private String reasoning;

    @Column(length = 32)
    private String status = "NEW";

    @Column(name = "surfaced_at", nullable = false, updatable = false)
    private Instant surfacedAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    @PreUpdate void onUpdate() { this.updatedAt = Instant.now(); }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getUserId() { return userId; }
    public void setUserId(UUID userId) { this.userId = userId; }
    public String getOpportunityId() { return opportunityId; }
    public void setOpportunityId(String opportunityId) { this.opportunityId = opportunityId; }
    public BigDecimal getScore() { return score; }
    public void setScore(BigDecimal score) { this.score = score; }
    public String getReasoning() { return reasoning; }
    public void setReasoning(String reasoning) { this.reasoning = reasoning; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Instant getSurfacedAt() { return surfacedAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
