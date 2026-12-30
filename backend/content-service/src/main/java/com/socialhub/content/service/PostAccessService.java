package com.socialhub.content.service;

import com.socialhub.content.client.ProfileServiceClient;
import com.socialhub.content.domain.Post;
import com.socialhub.content.repository.PostRepository;
import com.socialhub.content.service.PostVisibilityService.ViewerContext;
import com.socialhub.platform.common.web.ApiException;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Loads a post and re-authorizes the current viewer against fresh visibility data. */
@Service
public class PostAccessService {

    private final PostRepository postRepository;
    private final PostVisibilityService visibilityService;

    public PostAccessService(PostRepository postRepository, PostVisibilityService visibilityService) {
        this.postRepository = postRepository;
        this.visibilityService = visibilityService;
    }

    @Transactional(readOnly = true)
    public AccessiblePost requireAccessible(UUID viewerId, UUID postId) {
        Post post = postRepository
                .findById(postId)
                .orElseThrow(PostAccessService::postNotFound);
        ViewerContext context;
        try {
            context = visibilityService.loadContext(viewerId, post.getAuthorId());
        } catch (ApiException ex) {
            if (ex.getStatus() == HttpStatus.NOT_FOUND) {
                throw postNotFound();
            }
            throw ex;
        }
        if (!visibilityService.canView(post, context)) {
            throw postNotFound();
        }
        return new AccessiblePost(post, context);
    }

    public static ApiException postNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "POST_NOT_FOUND", "The requested post does not exist.");
    }

    public record AccessiblePost(Post post, ViewerContext context) {}
}
