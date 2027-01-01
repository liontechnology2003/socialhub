package com.socialhub.messaging.client;

import java.util.UUID;

/** Validates media attachments with media-service. */
public interface MediaClient {

    /**
     * Validates that the media exists, is READY, and is owned by the sender.
     * @return true if valid, false otherwise
     */
    boolean validateMedia(UUID mediaId, UUID ownerId);
}