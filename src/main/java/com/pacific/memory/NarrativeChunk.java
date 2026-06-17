package com.pacific.memory;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

/**
 * Raw narrative text the user told us, stored for semantic recall.
 *
 * The pgvector `embedding` column is NOT mapped as a JPA field — it is written
 * and queried via native SQL in NarrativeChunkRepository. This keeps the entity
 * free of any pgvector/Hibernate type coupling and guarantees portability.
 */
@Entity
@Table(name = "narrative_chunks")
public class NarrativeChunk {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String text;

    private String source = "chat";

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getUserId() { return userId; }
    public void setUserId(UUID userId) { this.userId = userId; }
    public String getText() { return text; }
    public void setText(String text) { this.text = text; }
    public String getSource() { return source; }
    public void setSource(String source) { this.source = source; }
    public Instant getCreatedAt() { return createdAt; }
}
