package com.pacific.notification;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class NotificationService {

    private final NotificationRepository repo;

    public NotificationService(NotificationRepository repo) { this.repo = repo; }

    @Transactional
    public Notification create(UUID userId, String type, String title, String body, Map<String, Object> payload) {
        Notification n = new Notification();
        n.setUserId(userId);
        n.setType(type);
        n.setTitle(title);
        n.setBody(body);
        n.setPayload(payload);
        return repo.save(n);
    }

    public List<Notification> list(UUID userId, boolean unreadOnly) {
        return unreadOnly
                ? repo.findByUserIdAndStatusOrderByCreatedAtDesc(userId, "UNREAD")
                : repo.findByUserIdOrderByCreatedAtDesc(userId);
    }

    public long unreadCount(UUID userId) { return repo.countByUserIdAndStatus(userId, "UNREAD"); }

    @Transactional
    public Notification markRead(UUID id) {
        Notification n = repo.findById(id).orElseThrow();
        n.setStatus("READ");
        return repo.save(n);
    }
}
