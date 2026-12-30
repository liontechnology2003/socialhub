package com.socialhub.media.storage;

import java.time.Duration;

/** Minimal object-storage contract used by Media Service (implemented over MinIO/S3). */
public interface ObjectStorage {

    /** Returns a short-lived URL that permits a single PUT of the object. */
    String presignPut(String objectKey, Duration ttl);

    /** Returns a short-lived URL that permits a GET of the object. */
    String presignGet(String objectKey, Duration ttl);

    /** Downloads an object, or returns {@code null} when the object does not exist. */
    byte[] download(String objectKey);

    /** Deletes an object if present. */
    void delete(String objectKey);
}
