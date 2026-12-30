package com.socialhub.group.web.dto;

import com.socialhub.group.domain.GroupVisibility;

/** Request to update a group. */
public record UpdateGroupRequest(String name, String description, GroupVisibility visibility) {}
