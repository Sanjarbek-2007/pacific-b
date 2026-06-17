package com.pacific.conversation;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface MessageRepository extends JpaRepository<Message, UUID> {
    List<Message> findByUserIdOrderByCreatedAtDesc(UUID userId, Pageable page);
    List<Message> findByUserIdOrderByCreatedAtAsc(UUID userId);
}
