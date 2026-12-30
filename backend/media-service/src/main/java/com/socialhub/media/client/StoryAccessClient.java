package com.socialhub.media.client;

import java.util.UUID;

/** Checks with Story Service whether a non-owner may access a media asset attached to an active story. */
public interface StoryAccessClient {

    boolean canViewMedia(UUID mediaId, UUID viewerId);
}
