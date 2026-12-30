package com.socialhub.media.service;

import org.springframework.http.HttpStatus;

/** Raised when an uploaded object fails content validation (SRS §12.4). */
public class ImageValidationException extends RuntimeException {

    private final HttpStatus status;
    private final String code;

    public ImageValidationException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }
}
