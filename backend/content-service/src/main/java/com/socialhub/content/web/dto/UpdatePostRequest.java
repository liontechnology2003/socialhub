package com.socialhub.content.web.dto;

import com.socialhub.content.domain.Audience;
import java.util.List;
import java.util.UUID;

public record UpdatePostRequest(
        String body, Audience audience, Boolean commentsEnabled, List<UUID> mediaIds) {}
