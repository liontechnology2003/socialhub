package com.socialhub.messaging.web;

import com.socialhub.messaging.domain.Conversation;
import com.socialhub.messaging.service.ConversationService;
import com.socialhub.messaging.web.dto.ConversationResponse;
import com.socialhub.messaging.web.dto.ConversationSummary;
import com.socialhub.messaging.web.dto.CreateConversationRequest;
import com.socialhub.platform.common.security.CurrentUser;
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
        UUID userId = CurrentUser.requireId();
        return service.listConversations().stream()
                .map(c -> ConversationSummary.from(c, List.of(userId)))
                .toList();
    }

    @PostMapping
    public ResponseEntity<ConversationResponse> create(
            @RequestBody CreateConversationRequest request) {
        Conversation conversation = service.createDirectConversation(request.otherUserId());
        var participantIds =
                List.of(CurrentUser.requireId(), request.otherUserId());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ConversationResponse.from(conversation, participantIds));
    }

    @GetMapping("/{conversationId}")
    public ConversationResponse get(@PathVariable UUID conversationId) {
        Conversation conversation = service.getConversation(conversationId);
        var participantIds =
                List.of(CurrentUser.requireId()); // simplified; full impl loads all participants
        return ConversationResponse.from(conversation, participantIds);
    }
}
