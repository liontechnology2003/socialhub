package com.socialhub.content.web;

import com.socialhub.content.service.CommentService;
import com.socialhub.content.service.PostService;
import com.socialhub.content.service.ReactionService;
import com.socialhub.content.service.ShareService;
import com.socialhub.content.web.dto.CommentResponse;
import com.socialhub.content.web.dto.CreateCommentRequest;
import com.socialhub.content.web.dto.CreatePostRequest;
import com.socialhub.content.web.dto.PageResponse;
import com.socialhub.content.web.dto.PostResponse;
import com.socialhub.content.web.dto.PostSearchResponse;
import com.socialhub.content.web.dto.ReactionRequest;
import com.socialhub.content.web.dto.ReactionResponse;
import com.socialhub.content.web.dto.ShareRequest;
import com.socialhub.content.web.dto.ShareResponse;
import com.socialhub.content.web.dto.UpdatePostRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/posts")
public class PostController {

    private final PostService postService;
    private final ReactionService reactionService;
    private final CommentService commentService;
    private final ShareService shareService;

    public PostController(
            PostService postService,
            ReactionService reactionService,
            CommentService commentService,
            ShareService shareService) {
        this.postService = postService;
        this.reactionService = reactionService;
        this.commentService = commentService;
        this.shareService = shareService;
    }

    @PostMapping
    public ResponseEntity<PostResponse> create(@Valid @RequestBody CreatePostRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(postService.create(request));
    }

    @GetMapping
    public PageResponse<PostResponse> listByAuthor(
            @RequestParam UUID authorId,
            @RequestParam(required = false) String cursor,
            @RequestParam(required = false) Integer limit) {
        return postService.listByAuthor(authorId, cursor, limit);
    }

    @GetMapping("/{postId}")
    public PostResponse get(@PathVariable UUID postId) {
        return postService.get(postId);
    }

    @GetMapping("/search")
    public Page<PostSearchResponse> searchPosts(
            @RequestParam String q,
            @RequestParam(required = false) String cursor,
            @RequestParam(defaultValue = "20") int limit) {
        return postService.searchPosts(q, cursor, limit);
    }

    @PatchMapping("/{postId}")
    public PostResponse update(@PathVariable UUID postId, @Valid @RequestBody UpdatePostRequest request) {
        return postService.update(postId, request);
    }

    @DeleteMapping("/{postId}")
    public ResponseEntity<Void> delete(@PathVariable UUID postId) {
        postService.delete(postId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{postId}/comments")
    public ResponseEntity<CommentResponse> comment(
            @PathVariable UUID postId, @Valid @RequestBody CreateCommentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(commentService.create(postId, request));
    }

    @PutMapping("/{postId}/reactions/me")
    public ReactionResponse setReaction(
            @PathVariable UUID postId, @Valid @RequestBody ReactionRequest request) {
        return reactionService.setReaction(postId, request.type());
    }

    @DeleteMapping("/{postId}/reactions/me")
    public ResponseEntity<Void> removeReaction(@PathVariable UUID postId) {
        reactionService.removeReaction(postId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{postId}/shares")
    public ResponseEntity<ShareResponse> share(
            @PathVariable UUID postId, @Valid @RequestBody ShareRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(shareService.share(postId, request));
    }
}
