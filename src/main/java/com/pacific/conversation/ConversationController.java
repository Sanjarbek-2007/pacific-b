package com.pacific.conversation;

import com.pacific.common.CurrentUser;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/chat")
public class ConversationController {

    private final ConversationService service;

    public ConversationController(ConversationService service) { this.service = service; }

    @GetMapping("/history")
    public List<Message> history(@RequestParam(defaultValue = "50") int limit) {
        return service.history(CurrentUser.id(), limit);
    }

    @PostMapping("/send")
    public Message send(@RequestBody Map<String, String> body) {
        String text = body.getOrDefault("text", "");
        return service.reply(CurrentUser.id(), text);
    }
}
