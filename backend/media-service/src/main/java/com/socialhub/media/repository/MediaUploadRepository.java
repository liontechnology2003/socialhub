package com.socialhub.media.repository;

import com.socialhub.media.domain.MediaUpload;
import com.socialhub.media.domain.UploadStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MediaUploadRepository extends JpaRepository<MediaUpload, UUID> {

    List<MediaUpload> findByStatusAndUploadExpiresAtBefore(UploadStatus status, Instant cutoff);
}
