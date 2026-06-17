package com.pacific.memory;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface FactRepository extends JpaRepository<Fact, UUID> {
    List<Fact> findByUserIdOrderByExtractedAtDesc(UUID userId);
    List<Fact> findByUserIdAndCategory(UUID userId, String category);
}
