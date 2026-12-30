package com.socialhub.messaging.web.dto;

import java.util.List;

/** Paginated message list response. */
public record MessagePageResponse(
        List<MessageResponse> messages, int page, int size, long totalElements, int totalPages) {}
