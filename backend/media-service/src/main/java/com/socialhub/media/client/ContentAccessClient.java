package com.socialhub.media.client;

import java.util.UUID;

/** Checks with Content Service whether a non-owner may access a media asset. */
public interface ContentAccessClient {

    boolean canViewMedia(UUID mediaId, UUID viewerId);
}
