package com.socialhub.messaging.client;

import java.util.UUID;

/** Updates user presence in Profile Service. */
public interface PresenceClient {

    void setOnline(UUID userId, boolean online);
}