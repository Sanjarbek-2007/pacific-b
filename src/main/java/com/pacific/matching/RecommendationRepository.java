package com.pacific.matching;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RecommendationRepository extends JpaRepository<Recommendation, UUID> {
    List<Recommendation> findByUserIdOrderBySurfacedAtDesc(UUID userId);
    List<Recommendation> findByUserIdAndStatus(UUID userId, String status);
    Optional<Recommendation> findByUserIdAndOpportunityId(UUID userId, String opportunityId);
}
