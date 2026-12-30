package com.socialhub.content.web.dto;

import java.util.UUID;

public record PostMediaResponse(
        UUID id, String mimeType, Long sizeBytes, Integer width, Integer height, String url) {}
