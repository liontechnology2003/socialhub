package com.socialhub.content.web.dto;

import com.socialhub.content.domain.ReportResourceType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record CreateReportRequest(
        @NotNull(message = "must not be null") ReportResourceType resourceType,
        @NotNull(message = "must not be null") UUID resourceId,
        @NotBlank(message = "must not be blank") String reason) {}
