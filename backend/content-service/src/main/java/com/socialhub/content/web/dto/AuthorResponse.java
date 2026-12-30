package com.socialhub.content.web.dto;

import java.util.UUID;

public record AuthorResponse(UUID id, String displayName, String accountVisibility) {}
