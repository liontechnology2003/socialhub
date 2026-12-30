package com.socialhub.media.storage;

/** Raised when the object store cannot be reached or returns an unexpected response. */
public class StorageException extends RuntimeException {

    public StorageException(String message, Throwable cause) {
        super(message, cause);
    }

    public StorageException(String message) {
        super(message);
    }
}
