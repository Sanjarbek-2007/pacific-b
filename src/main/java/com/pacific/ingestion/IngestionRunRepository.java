package com.pacific.ingestion;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface IngestionRunRepository extends JpaRepository<IngestionRun, UUID> {
    List<IngestionRun> findTop20BySourceIdOrderByStartedAtDesc(String sourceId);
    List<IngestionRun> findTop50ByOrderByStartedAtDesc();
}
