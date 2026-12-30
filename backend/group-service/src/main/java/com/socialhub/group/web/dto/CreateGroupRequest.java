package com.socialhub.group.web.dto;

import com.socialhub.group.domain.GroupVisibility;

/** Request to create a group. */
public record CreateGroupRequest(String name, String description, GroupVisibility visibility) {}
