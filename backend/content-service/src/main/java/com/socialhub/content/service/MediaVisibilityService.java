package com.socialhub.content.service;

import com.socialhub.content.domain.Post;
import com.socialhub.content.domain.PostMedia;
import com.socialhub.content.domain.PostStatus;
import com.socialhub.content.repository.PostMediaRepository;
import com.socialhub.content.repository.PostRepository;
import com.socialhub.content.service.PostVisibilityService.ViewerContext;
import com.socialhub.platform.common.web.ApiException;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Answers Media Service's access query: whether a media asset is attached to at
 * least one post the viewer may currently see. Never calls Media Service back.
 */
@Service
public class MediaVisibilityService {

    private final PostMediaRepository postMediaRepository;
    private final PostRepository postRepository;
    private final PostVisibilityService visibilityService;

    public MediaVisibilityService(
            PostMediaRepository postMediaRepository,
            PostRepository postRepository,
            PostVisibilityService visibilityService) {
        this.postMediaRepository = postMediaRepository;
        this.postRepository = postRepository;
        this.visibilityService = visibilityService;
    }

    @Transactional(readOnly = true)
    public boolean isVisibleToViewer(UUID mediaId, UUID viewerId) {
        List<PostMedia> links = postMediaRepository.findByMediaId(mediaId);
        if (links.isEmpty()) {
            return false;
        }
        for (PostMedia link : links) {
            Post post = postRepository.findById(link.getPostId()).orElse(null);
            if (post == null) {
                continue;
            }
            if (post.getAuthorId().equals(viewerId)) {
                return true;
            }
            if (post.getStatus() != PostStatus.PUBLISHED) {
                continue;
            }
            ViewerContext context;
            try {
                context = visibilityService.loadContext(viewerId, post.getAuthorId());
            } catch (ApiException ex) {
                if (ex.getStatus() == HttpStatus.NOT_FOUND) {
                    continue;
                }
                throw ex;
            }
            if (visibilityService.canView(post, context)) {
                return true;
            }
        }
        return false;
    }
}
