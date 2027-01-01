package com.socialhub.messaging.client;

import java.util.UUID;

/** Reads the caller's relationship context with another user from Social Graph Service. */
public interface RelationshipClient {

    RelationshipContext getContext(UUID targetUserId);

    record RelationshipContext(boolean friend, boolean following, boolean followedBy, boolean blocked) {}
}
