package com.socialhub.group.web.dto;

import java.util.UUID;

/** Request to add a member. */
public record AddMemberRequest(UUID userId, String role) {}
