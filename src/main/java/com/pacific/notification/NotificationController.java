package com.pacific.notification;

import com.pacific.common.CurrentUser;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationService service;

    public NotificationController(NotificationService service) { this.service = service; }

    @GetMapping
    public List<Notification> list(@RequestParam(defaultValue = "false") boolean unreadOnly) {
        return service.list(CurrentUser.id(), unreadOnly);
    }

    @GetMapping("/unread-count")
    public Map<String, Long> unread() {
        return Map.of("count", service.unreadCount(CurrentUser.id()));
    }

    @PostMapping("/{id}/read")
    public Notification read(@PathVariable UUID id) { return service.markRead(id); }
}
