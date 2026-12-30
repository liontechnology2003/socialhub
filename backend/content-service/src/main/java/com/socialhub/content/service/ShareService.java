package com.socialhub.content.service;

import com.socialhub.content.domain.PostShare;
import com.socialhub.content.repository.PostShareRepository;
import com.socialhub.content.web.dto.ShareRequest;
import com.socialhub.content.web.dto.ShareResponse;
import com.socialhub.platform.common.security.CurrentUser;
import com.socialhub.platform.common.web.ApiException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Shares reference the original post and are always re-authorized against it
 * (SRS BR-22), so a share can never widen the original audience.
 */
@Service
public class ShareService {

    private final PostShareRepository postShareRepository;
    private final PostAccessService postAccessService;

    public ShareService(PostShareRepository postShareRepository, PostAccessService postAccessService) {
        this.postShareRepository = postShareRepository;
        this.postAccessService = postAccessService;
    }

    @Transactional
    public ShareResponse share(UUID postId, ShareRequest request) {
        UUID userId = CurrentUser.requireId();
        postAccessService.requireAccessible(userId, postId);
        String message = null;
        if (request.message() != null) {
            String trimmed = request.message().trim();
            if (!trimmed.isEmpty()) {
                if (trimmed.length() > 500) {
                    throw new ApiException(
                            HttpStatus.BAD_REQUEST,
                            "VALIDATION_ERROR",
                            "Request validation failed.",
                            List.of("message: must be at most 500 characters"));
                }
                message = trimmed;
            }
        }
        PostShare share = postShareRepository.save(
                new PostShare(UUID.randomUUID(), postId, userId, message, Instant.now()));
        return new ShareResponse(
                share.getId(),
                share.getOriginalPostId(),
                share.getUserId(),
                share.getMessage(),
                share.getCreatedAt());
    }
}
