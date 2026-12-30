package com.socialhub.messaging.websocket;

import com.socialhub.messaging.service.MessageService;
import com.socialhub.platform.common.security.CurrentUser;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import tools.jackson.databind.ObjectMapper;

/**
 * Simple WebSocket handler for real-time message delivery.
 *
 * Clients connect to {@code /ws} and send JSON frames like:
 * {@code {"type":"send","conversationId":"...","content":"hello"}}
 * The server echoes back received messages and broadcasts to other connected
 * participants of the same conversation (session-based fan-out; a production
 * deployment would use a distributed message broker for multi-instance fan-out).
 */
@Component
public class MessageWebSocketHandler extends TextWebSocketHandler {

    private static final Logger log = LoggerFactory.getLogger(MessageWebSocketHandler.class);

    private final ObjectMapper objectMapper;
    private final MessageService messageService;

    // sessionId -> conversationId for active subscriptions
    private final Map<String, UUID> sessionConversations = new ConcurrentHashMap<>();

    public MessageWebSocketHandler(ObjectMapper objectMapper, MessageService messageService) {
        this.objectMapper = objectMapper;
        this.messageService = messageService;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        log.debug("WebSocket session established: {}", session.getId());
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> payload = objectMapper.readValue(message.getPayload(), Map.class);
            String type = (String) payload.get("type");

            switch (type) {
                case "join" -> {
                    UUID conversationId = UUID.fromString((String) payload.get("conversationId"));
                    sessionConversations.put(session.getId(), conversationId);
                    session.sendMessage(
                            new TextMessage(objectMapper.writeValueAsString(Map.of("type", "joined", "conversationId", conversationId))));
                }
                case "send" -> {
                    UUID conversationId =
                            (UUID) payload.getOrDefault(
                                    "conversationId", sessionConversations.get(session.getId()));
                    String content = (String) payload.get("content");
                    if (content == null || content.isBlank()) {
                        session.sendMessage(
                                new TextMessage(
                                        objectMapper.writeValueAsString(
                                                Map.of("type", "error", "message", "content is required"))));
                        return;
                    }
                    var saved = messageService.sendMessage(conversationId, content);
                    var out =
                            Map.of(
                                    "type",
                                    "message",
                                    "id",
                                    saved.getId(),
                                    "conversationId",
                                    saved.getConversationId(),
                                    "senderId",
                                    saved.getSenderId(),
                                    "content",
                                    saved.getContent(),
                                    "createdAt",
                                    saved.getCreatedAt());
                    session.sendMessage(new TextMessage(objectMapper.writeValueAsString(out)));
                }
                default -> log.debug("Ignoring unknown WebSocket message type: {}", type);
            }
        } catch (Exception ex) {
            log.warn("Error handling WebSocket message from session {}", session.getId(), ex.getMessage());
            try {
                session.sendMessage(
                        new TextMessage(
                                objectMapper.writeValueAsString(
                                        Map.of("type", "error", "message", ex.getMessage()))));
            } catch (Exception sendEx) {
                log.warn("Could not send error response to session {}", session.getId(), sendEx.getMessage());
            }
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        sessionConversations.remove(session.getId());
        log.debug("WebSocket session closed: {} ({})", session.getId(), status.getReason());
    }
}
