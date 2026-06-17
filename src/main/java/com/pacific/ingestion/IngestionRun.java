package com.pacific.ingestion;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "ingestion_runs")
public class IngestionRun {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "source_id", nullable = false)
    private String sourceId;

    @Column(name = "started_at", nullable = false)
    private Instant startedAt = Instant.now();

    @Column(name = "finished_at")
    private Instant finishedAt;

    @Column(name = "items_added")
    private int itemsAdded;

    @Column(name = "items_updated")
    private int itemsUpdated;

    @Column(name = "items_failed")
    private int itemsFailed;

    @Column(length = 32)
    private String status = "RUNNING";

    @Column(columnDefinition = "TEXT")
    private String error;

    public UUID getId() { return id; }
    public String getSourceId() { return sourceId; }
    public void setSourceId(String sourceId) { this.sourceId = sourceId; }
    public Instant getStartedAt() { return startedAt; }
    public void setStartedAt(Instant startedAt) { this.startedAt = startedAt; }
    public Instant getFinishedAt() { return finishedAt; }
    public void setFinishedAt(Instant finishedAt) { this.finishedAt = finishedAt; }
    public int getItemsAdded() { return itemsAdded; }
    public void setItemsAdded(int itemsAdded) { this.itemsAdded = itemsAdded; }
    public int getItemsUpdated() { return itemsUpdated; }
    public void setItemsUpdated(int itemsUpdated) { this.itemsUpdated = itemsUpdated; }
    public int getItemsFailed() { return itemsFailed; }
    public void setItemsFailed(int itemsFailed) { this.itemsFailed = itemsFailed; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getError() { return error; }
    public void setError(String error) { this.error = error; }
}
