package com.socialhub.content.client;

import java.util.UUID;

/** Reads account-level profile information needed for visibility decisions and search results. */
public interface ProfileServiceClient {

    UserProfileInfo getUser(UUID userId);

    record UserProfileInfo(UUID userId, String displayName, String accountVisibility, UUID avatarMediaId) {

        public UserProfileInfo(UUID userId, String displayName, String accountVisibility) {
            this(userId, displayName, accountVisibility, null);
        }
    }
}
