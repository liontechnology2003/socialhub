package com.socialhub.group.client;

import com.socialhub.platform.common.web.ApiException;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/**
 * Client for looking up profile information (display name) used when
 * composing notifications about group activity.
 */
public interface ProfileServiceClient {

    String getDisplayName(UUID userId);
}
