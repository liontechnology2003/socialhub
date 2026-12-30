package com.socialhub.content.client;

import java.util.UUID;

/** Retrieves media metadata (and a short-lived URL) from Media Service as the current caller. */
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
