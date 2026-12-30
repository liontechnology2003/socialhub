package com.socialhub.media.service;

import com.socialhub.media.config.MediaProperties;
import java.io.ByteArrayInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Iterator;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Validates the actual bytes of an uploaded image: size, magic-byte content
 * type, declared type consistency and pixel dimensions (SRS §12.4).
 */
@Component
public class ImageValidator {

    static {
        ImageIO.setUseCache(false);
    }

    private final MediaProperties properties;

    public ImageValidator(MediaProperties properties) {
        this.properties = properties;
    }

    public ValidatedImage validate(byte[] bytes, String declaredMimeType) {
        if (bytes == null || bytes.length == 0) {
            throw new ImageValidationException(
                    HttpStatus.BAD_REQUEST, "INVALID_IMAGE", "The uploaded file is empty.");
        }
        if (bytes.length > properties.maxSizeBytes()) {
            throw new ImageValidationException(
                    HttpStatus.PAYLOAD_TOO_LARGE,
                    "MEDIA_TOO_LARGE",
                    "The uploaded file exceeds the maximum allowed size.");
        }
        String detected = SupportedImageTypes.detect(bytes);
        if (detected == null || !SupportedImageTypes.isSupported(detected)) {
            throw new ImageValidationException(
                    HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                    "UNSUPPORTED_MEDIA_TYPE",
                    "The uploaded file is not a supported image format.");
        }
        if (!detected.equals(declaredMimeType)) {
            throw new ImageValidationException(
                    HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                    "UNSUPPORTED_MEDIA_TYPE",
                    "The uploaded file content does not match the declared content type.");
        }

        int width;
        int height;
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            if (input == null) {
                throw invalidImage();
            }
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw invalidImage();
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                width = reader.getWidth(0);
                height = reader.getHeight(0);
            } finally {
                reader.dispose();
            }
        } catch (ImageValidationException ex) {
            throw ex;
        } catch (Exception ex) {
            throw invalidImage();
        }
        if (width <= 0 || height <= 0) {
            throw invalidImage();
        }
        if (width > properties.maxDimension() || height > properties.maxDimension()) {
            throw new ImageValidationException(
                    HttpStatus.BAD_REQUEST,
                    "MEDIA_DIMENSIONS_EXCEEDED",
                    "The image dimensions exceed the maximum allowed size.");
        }
        return new ValidatedImage(detected, bytes.length, width, height, sha256Hex(bytes));
    }

    private static ImageValidationException invalidImage() {
        return new ImageValidationException(
                HttpStatus.BAD_REQUEST, "INVALID_IMAGE", "The uploaded file is not a valid image.");
    }

    public static String sha256Hex(byte[] bytes) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(bytes));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable", ex);
        }
    }
}
