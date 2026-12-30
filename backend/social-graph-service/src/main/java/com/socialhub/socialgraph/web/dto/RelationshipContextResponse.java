package com.socialhub.socialgraph.web.dto;

/**
 * Internal authorization context between the authenticated caller and another
 * user. Consumed by Content Service to enforce post visibility rules (BR-14 to
 * BR-24). {@code following} means the caller is an active follower of the
 * target; {@code followedBy} means the target actively follows the caller;
 * {@code blocked} is true when either user has blocked the other.
 */
public record RelationshipContextResponse(
        boolean friend, boolean following, boolean followedBy, boolean blocked) {}
