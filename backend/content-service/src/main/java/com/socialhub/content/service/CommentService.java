package com.socialhub.content.service;

import com.socialhub.content.domain.Comment;
import com.socialhub.content.domain.CommentStatus;
import com.socialhub.content.domain.Post;
import com.socialhub.content.repository.CommentRepository;
import com.socialhub.content.web.dto.CommentResponse;
import com.socialhub.content.web.dto.CreateCommentRequest;
import com.socialhub.content.web.dto.UpdateCommentRequest;
import com.socialhub.platform.common.outbox.OutboxService;
import com.socialhub.platform.common.security.CurrentUser;
import com.socialhub.platform.common.web.ApiException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CommentService {

    private final CommentRepository commentRepository;
    private final PostAccessService postAccessService;
    private final OutboxService outboxService;

    public CommentService(
            CommentRepository commentRepository,
            PostAccessService postAccessService,
            OutboxService outboxService) {
        this.commentRepository = commentRepository;
        this.postAccessService = postAccessService;
        this.outboxService = outboxService;
    }

    @Transactional
    public CommentResponse create(UUID postId, CreateCommentRequest request) {
        UUID authorId = CurrentUser.requireId();
        Post post = postAccessService.requireAccessible(authorId, postId).post();
        if (!post.isCommentsEnabled()) {
            throw new ApiException(
                    HttpStatus.FORBIDDEN,
                    "COMMENTS_DISABLED",
                    "Comments are disabled for this post.");
        }
        if (request.parentCommentId() != null) {
            commentRepository
                    .findById(request.parentCommentId())
                    .filter(comment -> comment.getStatus() == CommentStatus.ACTIVE)
                    .filter(comment -> comment.getPostId().equals(postId))
                    .orElseThrow(() -> new ApiException(
                            HttpStatus.NOT_FOUND,
                            "PARENT_COMMENT_NOT_FOUND",
                            "The parent comment does not exist on this post."));
        }
        String body = request.body().trim();
        Instant now = Instant.now();
        Comment comment = commentRepository.save(new Comment(
                UUID.randomUUID(), postId, authorId, request.parentCommentId(), body, now));
        UUID postAuthorId = post.getAuthorId();
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("commentId", comment.getId());
        payload.put("postId", postId);
        payload.put("authorId", authorId);
        payload.put("parentCommentId", comment.getParentCommentId());
        payload.put("createdAt", now);
        payload.put("postAuthorId", postAuthorId);
        outboxService.enqueue("CommentCreated", comment.getId(), payload);
        return PostService.toComment(comment, authorId);
    }

    @Transactional
    public CommentResponse update(UUID commentId, UpdateCommentRequest request) {
        UUID requesterId = CurrentUser.requireId();
        Comment comment = requireOwnedComment(commentId, requesterId);
        comment.edit(request.body().trim(), Instant.now());
        commentRepository.save(comment);
        return PostService.toComment(comment, requesterId);
    }

    @Transactional
    public void delete(UUID commentId) {
        UUID requesterId = CurrentUser.requireId();
        Comment comment = requireOwnedComment(commentId, requesterId);
        comment.delete(Instant.now());
        commentRepository.save(comment);
    }

    private Comment requireOwnedComment(UUID commentId, UUID requesterId) {
        Comment comment = commentRepository
                .findById(commentId)
                .filter(candidate -> candidate.getStatus() == CommentStatus.ACTIVE)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND, "COMMENT_NOT_FOUND", "The requested comment does not exist."));
        postAccessService.requireAccessible(requesterId, comment.getPostId());
        if (!comment.getAuthorId().equals(requesterId)) {
            throw new ApiException(
                    HttpStatus.FORBIDDEN, "COMMENT_NOT_OWNED", "You can only modify your own comments.");
        }
        return comment;
    }
}
