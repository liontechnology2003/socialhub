package com.socialhub.media.client;

import java.util.UUID;

/**
 * Internal client for messaging-service to validate media for chat attachments.
 * Fails closed (returns false/throws) when media service is unavailable.
 */
public interface MessageMediaClient {

    /**
     * Checks if media exists, is READY, and is owned by the given user.
     * Used by messaging-service when sending a media message.
     */
    boolean validateMediaForMessage(UUID mediaId, UUID ownerId);
}