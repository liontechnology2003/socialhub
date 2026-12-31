package com.socialhub.content.service;

import com.socialhub.content.domain.Post;
import com.socialhub.content.domain.Reaction;
import com.socialhub.content.domain.ReactionType;
import com.socialhub.content.repository.ReactionRepository;
import com.socialhub.content.web.dto.ReactionResponse;
import com.socialhub.platform.common.outbox.OutboxService;
import com.socialhub.platform.common.security.CurrentUser;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReactionService {

    private final ReactionRepository reactionRepository;
    private final PostAccessService postAccessService;
    private final OutboxService outboxService;

    public ReactionService(
            ReactionRepository reactionRepository,
            PostAccessService postAccessService,
            OutboxService outboxService) {
        this.reactionRepository = reactionRepository;
        this.postAccessService = postAccessService;
        this.outboxService = outboxService;
    }

    @Transactional
    public ReactionResponse setReaction(UUID postId, ReactionType type) {
        UUID userId = CurrentUser.requireId();
        postAccessService.requireAccessible(userId, postId);
        Reaction existing = reactionRepository.findByPostIdAndUserId(postId, userId).orElse(null);
        boolean created = existing == null;
        boolean changed = false;
        if (created) {
            try {
                reactionRepository.saveAndFlush(new Reaction(UUID.randomUUID(), postId, userId, type, Instant.now()));
            } catch (DataIntegrityViolationException ex) {
                existing = reactionRepository.findByPostIdAndUserId(postId, userId).orElseThrow(() -> ex);
                created = false;
            }
        }
        if (!created && existing.getReactionType() != type) {
            existing.changeType(type);
            reactionRepository.save(existing);
            changed = true;
        }
        if (created || changed) {
            Post post = postAccessService.requireAccessible(userId, postId).post();
            UUID postAuthorId = post.getAuthorId();
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("postId", postId);
            payload.put("userId", userId);
            payload.put("reactionType", type.name());
            payload.put("postAuthorId", postAuthorId);
            outboxService.enqueue("PostLiked", postId, payload);
        }
        return toResponse(postId, userId, type);
    }

    @Transactional
    public void removeReaction(UUID postId) {
        UUID userId = CurrentUser.requireId();
        postAccessService.requireAccessible(userId, postId);
        reactionRepository.findByPostIdAndUserId(postId, userId).ifPresent(reactionRepository::delete);
    }

    private ReactionResponse toResponse(UUID postId, UUID userId, ReactionType type) {
        Map<String, Long> counts = PostService.emptyReactionCounts();
        long total = 0;
        for (Reaction reaction : reactionRepository.findByPostId(postId)) {
            counts.merge(reaction.getReactionType().name(), 1L, Long::sum);
            total++;
        }
        return new ReactionResponse(postId, userId, type, counts, total);
    }
}
