package com.socialhub.messaging.web;

import com.socialhub.messaging.domain.Message;
import com.socialhub.messaging.service.MessageService;
import com.socialhub.messaging.web.dto.MessageCursorResponse;
import com.socialhub.messaging.web.dto.MessagePageResponse;
import com.socialhub.messaging.web.dto.MessageResponse;
import com.socialhub.messaging.web.dto.SendMessageRequest;
import com.socialhub.platform.common.security.CurrentUser;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/conversations/{conversationId}/messages")
public class MessageController {

    private final MessageService service;

    public MessageController(MessageService service) {
        this.service = service;
    }

    @GetMapping
    public MessagePageResponse list(
            @PathVariable UUID conversationId,
            @PageableDefault(size = 50, sort = "createdAt", direction = org.springframework.data.domain.Sort.Direction.DESC) Pageable pageable) {
        var page = service.getMessages(conversationId, pageable);
        var messages = page.getContent().stream().map(MessageResponse::from).toList();
        return new MessagePageResponse(
                messages,
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages());
    }

    @GetMapping("/cursor")
    public MessageCursorResponse cursor(
            @PathVariable UUID conversationId,
            @RequestParam(name = "before", required = false) String before,
            @RequestParam(name = "limit", defaultValue = "50") int limit) {
        MessageService.CursorPage page =
                service.getMessageCursorPage(CurrentUser.requireId(), conversationId, before, limit);
        return new MessageCursorResponse(
                page.messages().stream().map(MessageResponse::from).toList(), page.nextCursor());
    }

    @PostMapping
    public ResponseEntity<MessageResponse> send(
            @PathVariable UUID conversationId, @RequestBody SendMessageRequest request) {
        Message message;
        if (request != null && request.mediaId() != null) {
            if (request.durationSeconds() != null) {
                message = service.sendAudioMessage(CurrentUser.requireId(), conversationId, request.mediaId(), request.durationSeconds());
            } else {
                message = service.sendMediaMessage(CurrentUser.requireId(), conversationId, request.mediaId(), request.caption());
            }
        } else {
            message = service.sendMessage(conversationId, request == null ? null : request.content());
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(MessageResponse.from(message));
    }

    @PatchMapping("/{messageId}/read")
    public ResponseEntity<Void> markRead(@PathVariable UUID conversationId, @PathVariable UUID messageId) {
        service.markRead(conversationId, messageId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/since")
    public List<MessageResponse> since(
            @PathVariable UUID conversationId,
            @RequestParam("after") Instant after) {
        return service.getMessagesAfter(conversationId, after).stream()
                .map(MessageResponse::from)
                .toList();
    }
}
