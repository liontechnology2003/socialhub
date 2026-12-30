package com.socialhub.media.service;

import com.socialhub.media.client.ContentAccessClient;
import com.socialhub.media.client.StoryAccessClient;
import com.socialhub.media.config.MediaProperties;
import com.socialhub.media.domain.MediaAsset;
import com.socialhub.media.domain.MediaStatus;
import com.socialhub.media.domain.MediaUpload;
import com.socialhub.media.domain.UploadStatus;
import com.socialhub.media.repository.MediaAssetRepository;
import com.socialhub.media.repository.MediaUploadRepository;
import com.socialhub.media.storage.ObjectStorage;
import com.socialhub.media.storage.StorageException;
import com.socialhub.media.web.dto.CreateUploadRequest;
import com.socialhub.media.web.dto.MediaResponse;
import com.socialhub.media.web.dto.UploadInitResponse;
import com.socialhub.platform.common.outbox.OutboxService;
import com.socialhub.platform.common.web.ApiException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MediaService {

    private static final Logger log = LoggerFactory.getLogger(MediaService.class);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final MediaAssetRepository assetRepository;
    private final MediaUploadRepository uploadRepository;
    private final ObjectStorage objectStorage;
    private final OutboxService outboxService;
    private final MediaProperties properties;
    private final ImageValidator imageValidator;
    private final ContentAccessClient contentAccessClient;
    private final StoryAccessClient storyAccessClient;

    public MediaService(
            MediaAssetRepository assetRepository,
            MediaUploadRepository uploadRepository,
            ObjectStorage objectStorage,
            OutboxService outboxService,
            MediaProperties properties,
            ImageValidator imageValidator,
            ContentAccessClient contentAccessClient,
            StoryAccessClient storyAccessClient) {
        this.assetRepository = assetRepository;
        this.uploadRepository = uploadRepository;
        this.objectStorage = objectStorage;
        this.outboxService = outboxService;
        this.properties = properties;
        this.imageValidator = imageValidator;
        this.contentAccessClient = contentAccessClient;
        this.storyAccessClient = storyAccessClient;
    }

    @Transactional
    public UploadInitResponse initUpload(UUID ownerId, CreateUploadRequest request) {
        String contentType = request.contentType().trim().toLowerCase();
        if (!SupportedImageTypes.isSupported(contentType)) {
            throw new ApiException(
                    HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                    "UNSUPPORTED_MEDIA_TYPE",
                    "Only JPEG, PNG and GIF images are supported.");
        }
        if (request.sizeBytes() > properties.maxSizeBytes()) {
            throw new ApiException(
                    HttpStatus.PAYLOAD_TOO_LARGE,
                    "MEDIA_TOO_LARGE",
                    "The file exceeds the maximum allowed size.");
        }

        Instant now = Instant.now();
        UUID mediaId = UUID.randomUUID();
        UUID uploadId = UUID.randomUUID();
        String objectKey = generateObjectKey(ownerId, mediaId, contentType);
        Instant expiresAt = now.plus(properties.uploadUrlTtl());

        MediaAsset asset = assetRepository.save(new MediaAsset(mediaId, ownerId, objectKey, now));
        MediaUpload upload = uploadRepository.save(new MediaUpload(
                uploadId, mediaId, expiresAt, contentType, request.sizeBytes(), now));

        String uploadUrl = objectStorage.presignPut(objectKey, properties.uploadUrlTtl());
        return new UploadInitResponse(
                upload.getId(),
                asset.getId(),
                uploadUrl,
                "PUT",
                Map.of("Content-Type", contentType),
                expiresAt);
    }

    @Transactional(noRollbackFor = ApiException.class)
    public MediaResponse completeUpload(UUID ownerId, UUID uploadId) {
        MediaUpload upload = uploadRepository
                .findById(uploadId)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND, "UPLOAD_NOT_FOUND", "The requested upload does not exist."));
        MediaAsset asset = assetRepository
                .findById(upload.getMediaId())
                .orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND, "MEDIA_NOT_FOUND", "The requested media does not exist."));
        if (!asset.getOwnerId().equals(ownerId)) {
            throw new ApiException(
                    HttpStatus.FORBIDDEN, "UPLOAD_NOT_OWNED", "You do not own this upload.");
        }
        if (upload.getStatus() == UploadStatus.COMPLETED) {
            return toResponse(asset, true);
        }
        if (upload.getStatus() == UploadStatus.REJECTED) {
            throw new ApiException(
                    HttpStatus.CONFLICT, "UPLOAD_REJECTED", "This upload was rejected.");
        }
        Instant now = Instant.now();
        if (upload.getStatus() == UploadStatus.EXPIRED || now.isAfter(upload.getUploadExpiresAt())) {
            if (upload.getStatus() == UploadStatus.INITIATED) {
                upload.markExpired(now);
                uploadRepository.save(upload);
            }
            throw new ApiException(
                    HttpStatus.CONFLICT, "UPLOAD_EXPIRED", "This upload URL has expired.");
        }

        byte[] bytes;
        try {
            bytes = objectStorage.download(asset.getObjectKey());
        } catch (StorageException ex) {
            log.warn("Object storage download failed for media {}", asset.getId(), ex);
            throw new ApiException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "STORAGE_UNAVAILABLE",
                    "Media storage is temporarily unavailable.");
        }
        if (bytes == null) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "UPLOAD_NOT_RECEIVED",
                    "The file has not been uploaded yet.");
        }

        try {
            ValidatedImage image = imageValidator.validate(bytes, upload.getDeclaredMimeType());
            asset.markReady(
                    image.mimeType(),
                    image.sizeBytes(),
                    image.width(),
                    image.height(),
                    image.checksum(),
                    now);
            upload.markCompleted(now);
            assetRepository.save(asset);
            uploadRepository.save(upload);

            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("mediaId", asset.getId());
            payload.put("ownerId", asset.getOwnerId());
            payload.put("mimeType", asset.getMimeType());
            payload.put("sizeBytes", asset.getSizeBytes());
            payload.put("width", asset.getWidth());
            payload.put("height", asset.getHeight());
            outboxService.enqueue("MediaReady", asset.getId(), payload);
            return toResponse(asset, true);
        } catch (ImageValidationException ex) {
            upload.markRejected(now);
            asset.markRejected(now);
            uploadRepository.save(upload);
            assetRepository.save(asset);
            try {
                objectStorage.delete(asset.getObjectKey());
            } catch (StorageException deleteEx) {
                log.warn("Could not delete rejected object for media {}", asset.getId(), deleteEx);
            }
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("mediaId", asset.getId());
            payload.put("ownerId", asset.getOwnerId());
            payload.put("reason", ex.getCode());
            outboxService.enqueue("MediaRejected", asset.getId(), payload);
            throw new ApiException(ex.getStatus(), ex.getCode(), ex.getMessage());
        }
    }

    @Transactional(readOnly = true)
    public MediaResponse getMedia(UUID mediaId, UUID viewerId) {
        MediaAsset asset = assetRepository
                .findById(mediaId)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND, "MEDIA_NOT_FOUND", "The requested media does not exist."));
        if (asset.getOwnerId().equals(viewerId)) {
            return toResponse(asset, asset.getStatus() == MediaStatus.READY);
        }
        if (asset.getStatus() != MediaStatus.READY) {
            throw mediaNotFound();
        }
        if (!contentAccessClient.canViewMedia(mediaId, viewerId)
                && !storyAccessClient.canViewMedia(mediaId, viewerId)) {
            throw mediaNotFound();
        }
        return toResponse(asset, true);
    }

    private MediaResponse toResponse(MediaAsset asset, boolean includeUrl) {
        String url = null;
        if (includeUrl && asset.getStatus() == MediaStatus.READY && asset.getMimeType() != null) {
            url = objectStorage.presignGet(asset.getObjectKey(), properties.downloadUrlTtl());
        }
        return new MediaResponse(
                asset.getId(),
                asset.getOwnerId(),
                asset.getMimeType(),
                asset.getSizeBytes(),
                asset.getWidth(),
                asset.getHeight(),
                asset.getChecksum(),
                asset.getStatus(),
                asset.getCreatedAt(),
                url);
    }

    private static ApiException mediaNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "MEDIA_NOT_FOUND", "The requested media does not exist.");
    }

    private static String generateObjectKey(UUID ownerId, UUID mediaId, String contentType) {
        byte[] random = new byte[16];
        RANDOM.nextBytes(random);
        String token = HexFormat.of().formatHex(random);
        return ownerId + "/" + mediaId + "/" + token + "." + SupportedImageTypes.extensionFor(contentType);
    }
}
