package com.socialhub.story.client;

import java.util.Set;
import java.util.UUID;

public interface RelationshipClient {

    RelationshipContext getContext(UUID targetUserId);

    Set<UUID> listConnectedAuthorIds();

    record RelationshipContext(boolean friend, boolean following, boolean followedBy, boolean blocked) {}
}
