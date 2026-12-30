package com.socialhub.content.service;

import com.socialhub.content.client.ProfileServiceClient;
import com.socialhub.content.client.ProfileServiceClient.UserProfileInfo;
import com.socialhub.content.client.RelationshipClient;
import com.socialhub.content.client.RelationshipClient.RelationshipContext;
import com.socialhub.content.domain.Post;
import com.socialhub.content.domain.PostStatus;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Implements SRS BR-14 to BR-24: the most restrictive of account privacy and
 * post audience applies, blocks override everything, and external authorization
 * checks fail closed when the owning services are unavailable.
 */
@Service
public class PostVisibilityService {

    private static final RelationshipContext NO_RELATIONSHIP =
            new RelationshipContext(false, false, false, false);

    private final ProfileServiceClient profileServiceClient;
    private final RelationshipClient relationshipClient;

    public PostVisibilityService(
            ProfileServiceClient profileServiceClient, RelationshipClient relationshipClient) {
        this.profileServiceClient = profileServiceClient;
        this.relationshipClient = relationshipClient;
    }

    public ViewerContext loadContext(UUID viewerId, UUID authorId) {
        UserProfileInfo author = profileServiceClient.getUser(authorId);
        RelationshipContext relationship =
                viewerId.equals(authorId) ? NO_RELATIONSHIP : relationshipClient.getContext(authorId);
        return new ViewerContext(viewerId, author, relationship);
    }

    public boolean canView(Post post, ViewerContext context) {
        if (context.viewerId().equals(post.getAuthorId())) {
            return true;
        }
        if (post.getStatus() != PostStatus.PUBLISHED) {
            return false;
        }
        if (context.relationship().blocked()) {
            return false;
        }
        boolean privateAccount = "PRIVATE".equalsIgnoreCase(context.author().accountVisibility());
        if (privateAccount && !(context.relationship().friend() || context.relationship().following())) {
            return false;
        }
        return switch (post.getAudience()) {
            case PUBLIC -> true;
            case FRIENDS -> context.relationship().friend();
            case FOLLOWERS -> context.relationship().following();
            case ONLY_ME -> false;
        };
    }

    public record ViewerContext(UUID viewerId, UserProfileInfo author, RelationshipContext relationship) {}
}
