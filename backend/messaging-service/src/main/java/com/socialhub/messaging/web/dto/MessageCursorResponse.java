package com.socialhub.messaging.web.dto;

import java.util.List;

/** Cursor-paginated message history response (newest-first). */
public record MessageCursorResponse(List<MessageResponse> items, String nextCursor) {}
