package com.socialhub.content.web.dto;

import com.socialhub.content.domain.ReportResourceType;
import com.socialhub.content.domain.ReportStatus;
import java.time.Instant;
import java.util.UUID;

public record ReportResponse(
        UUID id,
        UUID reporterId,
        ReportResourceType resourceType,
        UUID resourceId,
        String reason,
        ReportStatus status,
        Instant createdAt) {}
