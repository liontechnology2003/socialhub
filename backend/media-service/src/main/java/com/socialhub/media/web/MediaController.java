package com.socialhub.media.web;

import com.socialhub.media.service.MediaService;
import com.socialhub.media.web.dto.CreateUploadRequest;
import com.socialhub.media.web.dto.MediaResponse;
import com.socialhub.media.web.dto.UploadInitResponse;
import com.socialhub.platform.common.security.CurrentUser;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/media")
public class MediaController {

    private final MediaService mediaService;

    public MediaController(MediaService mediaService) {
        this.mediaService = mediaService;
    }

    @PostMapping("/uploads")
    public ResponseEntity<UploadInitResponse> initUpload(@Valid @RequestBody CreateUploadRequest request) {
        UUID ownerId = CurrentUser.requireId();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(mediaService.initUpload(ownerId, request));
    }

    @PostMapping("/uploads/{uploadId}/complete")
    public MediaResponse completeUpload(@PathVariable UUID uploadId) {
        UUID ownerId = CurrentUser.requireId();
        return mediaService.completeUpload(ownerId, uploadId);
    }

    @GetMapping("/{mediaId}")
    public MediaResponse getMedia(@PathVariable UUID mediaId) {
        UUID viewerId = CurrentUser.requireId();
        return mediaService.getMedia(mediaId, viewerId);
    }
}
