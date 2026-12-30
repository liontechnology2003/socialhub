package com.socialhub.story.client;

import java.util.UUID;

public interface MediaServiceClient {

    MediaInfo getMedia(UUID mediaId);

    record MediaInfo(
            UUID id,
            UUID ownerId,
            String mimeType,
            Long sizeBytes,
            Integer width,
            Integer height,
            String status,
            String url) {}
}
