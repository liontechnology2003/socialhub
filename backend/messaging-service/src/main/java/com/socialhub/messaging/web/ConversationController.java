package com.socialhub.messaging.web;

import com.socialhub.messaging.domain.Conversation;
import com.socialhub.messaging.service.ConversationService;
import com.socialhub.messaging.web.dto.ConversationResponse;
import com.socialhub.messaging.web.dto.ConversationSummary;
import com.socialhub.messaging.web.dto.CreateConversationRequest;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/conversations")
public class ConversationController {

    private final ConversationService service;

    public ConversationController(ConversationService service) {
        this.service = service;
    }

    @GetMapping
    public List<ConversationSummary> list() {
        return service.listSummaries();
    }

    @PostMapping
    public ResponseEntity<ConversationResponse> create(@RequestBody CreateConversationRequest request) {
        Conversation conversation =
                service.createDirectConversation(request == null ? null : request.otherUserId());
        List<UUID> participantIds = service.getParticipantIds(conversation.getId());
        return ResponseEntity.status(HttpStatus.CREATED).body(ConversationResponse.from(conversation, participantIds));
    }

    @GetMapping("/{conversationId}")
    public ConversationResponse get(@PathVariable UUID conversationId) {
        Conversation conversation = service.getConversation(conversationId);
        List<UUID> participantIds = service.getParticipantIds(conversationId);
        return ConversationResponse.from(conversation, participantIds);
    }
}
