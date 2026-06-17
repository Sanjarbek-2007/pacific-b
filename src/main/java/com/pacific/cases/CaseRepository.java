package com.pacific.cases;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface CaseRepository extends JpaRepository<UserCase, UUID> {
    List<UserCase> findByUserIdAndStatusOrderByLastActivityAtDesc(UUID userId, String status);
    List<UserCase> findByUserIdOrderByLastActivityAtDesc(UUID userId);
}
