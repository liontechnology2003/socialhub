package com.socialhub.story.service;

import com.socialhub.story.client.ProfileServiceClient;
import com.socialhub.story.client.ProfileServiceClient.UserProfileInfo;
import com.socialhub.story.client.RelationshipClient;
import com.socialhub.story.client.RelationshipClient.RelationshipContext;
import com.socialhub.story.domain.Story;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class StoryVisibilityService {

    private static final RelationshipContext NO_RELATIONSHIP =
            new RelationshipContext(false, false, false, false);

    private final ProfileServiceClient profileServiceClient;
    private final RelationshipClient relationshipClient;

    public StoryVisibilityService(
            ProfileServiceClient profileServiceClient, RelationshipClient relationshipClient) {
        this.profileServiceClient = profileServiceClient;
        this.relationshipClient = relationshipClient;
    }

    public ViewerContext loadContext(UUID viewerId, UUID ownerId) {
        UserProfileInfo owner = profileServiceClient.getUser(ownerId);
        RelationshipContext relationship =
                viewerId.equals(ownerId) ? NO_RELATIONSHIP : relationshipClient.getContext(ownerId);
        return new ViewerContext(viewerId, owner, relationship);
    }

    public boolean canView(Story story, ViewerContext context, Instant now) {
        if (!story.isActiveAt(now)) {
            return false;
        }
        if (context.viewerId().equals(story.getOwnerId())) {
            return true;
        }
        if (context.relationship().blocked()) {
            return false;
        }
        boolean privateAccount = "PRIVATE".equalsIgnoreCase(context.owner().accountVisibility());
        if (privateAccount && !(context.relationship().friend() || context.relationship().following())) {
            return false;
        }
        return switch (story.getAudience()) {
            case PUBLIC -> true;
            case FRIENDS -> context.relationship().friend();
            case FOLLOWERS -> context.relationship().following();
            case ONLY_ME -> false;
        };
    }

    public record ViewerContext(UUID viewerId, UserProfileInfo owner, RelationshipContext relationship) {}
}
