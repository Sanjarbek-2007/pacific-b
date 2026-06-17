package com.pacific.notification;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface NotificationRepository extends JpaRepository<Notification, UUID> {
    List<Notification> findByUserIdOrderByCreatedAtDesc(UUID userId);
    List<Notification> findByUserIdAndStatusOrderByCreatedAtDesc(UUID userId, String status);
    long countByUserIdAndStatus(UUID userId, String status);
}
