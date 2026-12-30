package com.socialhub.media.service;

import java.util.Map;

/** Explicit allow-list of image formats supported by Media Service. */
public final class SupportedImageTypes {

    public static final String JPEG = "image/jpeg";
    public static final String PNG = "image/png";
    public static final String GIF = "image/gif";

    private static final Map<String, String> EXTENSIONS = Map.of(
            JPEG, "jpg",
            PNG, "png",
            GIF, "gif");

    private SupportedImageTypes() {}

    public static boolean isSupported(String mimeType) {
        return mimeType != null && EXTENSIONS.containsKey(mimeType);
    }

    public static String extensionFor(String mimeType) {
        String extension = EXTENSIONS.get(mimeType);
        if (extension == null) {
            throw new IllegalArgumentException("Unsupported media type: " + mimeType);
        }
        return extension;
    }

    /** Sniffs the actual content type from magic bytes; returns null when unknown. */
    public static String detect(byte[] bytes) {
        if (startsWith(bytes, 0xFF, 0xD8, 0xFF)) {
            return JPEG;
        }
        if (startsWith(bytes, 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)) {
            return PNG;
        }
        if (bytes.length >= 6) {
            String header = new String(bytes, 0, 6, java.nio.charset.StandardCharsets.US_ASCII);
            if ("GIF87a".equals(header) || "GIF89a".equals(header)) {
                return GIF;
            }
        }
        return null;
    }

    private static boolean startsWith(byte[] bytes, int... signature) {
        if (bytes.length < signature.length) {
            return false;
        }
        for (int i = 0; i < signature.length; i++) {
            if ((bytes[i] & 0xFF) != signature[i]) {
                return false;
            }
        }
        return true;
    }
}
