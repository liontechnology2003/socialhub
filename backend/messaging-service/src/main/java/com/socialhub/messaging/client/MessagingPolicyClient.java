package com.socialhub.messaging.client;

import java.util.Optional;
import java.util.UUID;

/** Reads a user's messaging permission from Profile Service. */
public interface MessagingPolicyClient {

    /**
     * Returns the recipient's message permission (EVERYONE, FOLLOWERS, NOBODY),
     * or empty when the user/profile does not exist.
     */
    Optional<String> findMessagePermission(UUID userId);
}
