package com.socialhub.notification.domain;

/** Categories of notification that the platform can emit to a user. */
public enum NotificationType {
    SYSTEM,
    FRIEND_REQUEST,
    FOLLOW,
    LIKE,
    COMMENT,
    MENTION,
    STORY,
    MESSAGE,
    WELCOME
}
