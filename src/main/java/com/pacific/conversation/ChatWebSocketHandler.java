package com.pacific.conversation;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pacific.auth.JwtService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Real-time chat over WebSocket.
 *
 * Wire protocol (JSON text frames):
 *   Client → server: { "token": "<jwt>", "text": "..." }
 *   Server → client: { "role": "user|assistant", "id": "...", "content": "..." }
 *
 * The token is sent on every message (rather than once at connect) to keep
 * this stateless and friendly to load balancers.
 */
@Component
public class ChatWebSocketHandler extends TextWebSocketHandler {

    private static final Logger log = LoggerFactory.getLogger(ChatWebSocketHandler.class);

    private final JwtService jwt;
    private final ConversationService convo;
    private final ObjectMapper mapper = new ObjectMapper();

    public ChatWebSocketHandler(JwtService jwt, ConversationService convo) {
        this.jwt = jwt;
        this.convo = convo;
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
        Map<String, String> incoming = mapper.readValue(message.getPayload(),
                mapper.getTypeFactory().constructMapType(Map.class, String.class, String.class));
        String token = incoming.get("token");
        String text = incoming.get("text");
        if (token == null || text == null) {
            session.sendMessage(new TextMessage("{\"error\":\"token and text required\"}"));
            return;
        }
        UUID userId;
        try { userId = jwt.userIdOf(token); }
        catch (Exception e) {
            session.sendMessage(new TextMessage("{\"error\":\"invalid token\"}"));
            session.close(CloseStatus.NOT_ACCEPTABLE);
            return;
        }

        // Echo user message immediately
        session.sendMessage(new TextMessage(mapper.writeValueAsString(Map.of(
                "role", "user", "content", text
        ))));

        Message reply = convo.reply(userId, text);
        session.sendMessage(new TextMessage(mapper.writeValueAsString(Map.of(
                "role", "assistant",
                "id", reply.getId().toString(),
                "content", reply.getContent()
        ))));
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        log.debug("WS closed: {}", status);
    }
}
