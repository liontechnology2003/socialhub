package com.socialhub.content.client;

import java.util.UUID;

/** Reads account-level profile information needed for visibility decisions. */
public interface ProfileServiceClient {

    UserProfileInfo getUser(UUID userId);

    record UserProfileInfo(UUID userId, String displayName, String accountVisibility) {}
}
