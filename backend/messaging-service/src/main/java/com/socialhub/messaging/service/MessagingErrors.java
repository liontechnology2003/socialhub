package com.socialhub.messaging.service;

import com.socialhub.platform.common.web.ApiException;
import java.util.List;
import org.springframework.http.HttpStatus;

/** Shared resource-level errors for messaging endpoints. */
final class MessagingErrors {

    private MessagingErrors() {}

    static ApiException conversationNotFound() {
        return new ApiException(
                HttpStatus.NOT_FOUND, "CONVERSATION_NOT_FOUND", "The requested conversation does not exist.");
    }

    static ApiException conversationForbidden() {
        return new ApiException(
                HttpStatus.FORBIDDEN,
                "CONVERSATION_FORBIDDEN",
                "You do not have permission to access this conversation.");
    }

    static ApiException messageNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "MESSAGE_NOT_FOUND", "The requested message does not exist.");
    }

    static ApiException validation(String message, String detail) {
        return new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", message, List.of(detail));
    }
}
