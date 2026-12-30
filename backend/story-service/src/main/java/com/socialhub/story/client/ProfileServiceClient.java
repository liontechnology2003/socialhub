package com.socialhub.story.client;

import java.util.UUID;

public interface ProfileServiceClient {

    UserProfileInfo getUser(UUID userId);

    record UserProfileInfo(UUID userId, String displayName, String accountVisibility) {}
}
