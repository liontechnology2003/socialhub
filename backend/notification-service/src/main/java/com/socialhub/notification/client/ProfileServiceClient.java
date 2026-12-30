package com.socialhub.notification.client;

import com.socialhub.platform.common.web.ApiException;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Client for looking up profile information (display name) used when
 * composing notification titles and bodies.
 */
public interface ProfileServiceClient {

    String getDisplayName(UUID userId);
}
