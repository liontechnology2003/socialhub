package com.socialhub.socialgraph.client;

import java.util.UUID;

/** Reads the target account's visibility from Profile Service (fail closed). */
public interface AccountVisibilityClient {

    AccountVisibility getAccountVisibility(UUID userId);
}
