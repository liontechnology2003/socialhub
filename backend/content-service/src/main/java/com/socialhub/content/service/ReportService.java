package com.socialhub.content.service;

import com.socialhub.content.domain.Comment;
import com.socialhub.content.domain.CommentStatus;
import com.socialhub.content.domain.ContentReport;
import com.socialhub.content.domain.ReportResourceType;
import com.socialhub.content.repository.CommentRepository;
import com.socialhub.content.repository.ContentReportRepository;
import com.socialhub.content.web.dto.CreateReportRequest;
import com.socialhub.content.web.dto.ReportResponse;
import com.socialhub.platform.common.security.CurrentUser;
import com.socialhub.platform.common.web.ApiException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReportService {

    private final ContentReportRepository reportRepository;
    private final CommentRepository commentRepository;
    private final PostAccessService postAccessService;

    public ReportService(
            ContentReportRepository reportRepository,
            CommentRepository commentRepository,
            PostAccessService postAccessService) {
        this.reportRepository = reportRepository;
        this.commentRepository = commentRepository;
        this.postAccessService = postAccessService;
    }

    @Transactional
    public ReportResponse create(CreateReportRequest request) {
        UUID reporterId = CurrentUser.requireId();
        String reason = request.reason().trim();
        if (reason.length() < 5) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "VALIDATION_ERROR",
                    "Request validation failed.",
                    List.of("reason: must be at least 5 characters"));
        }
        if (reason.length() > 500) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "VALIDATION_ERROR",
                    "Request validation failed.",
                    List.of("reason: must be at most 500 characters"));
        }
        if (request.resourceType() == ReportResourceType.POST) {
            postAccessService.requireAccessible(reporterId, request.resourceId());
        } else {
            Comment comment = commentRepository
                    .findById(request.resourceId())
                    .filter(candidate -> candidate.getStatus() == CommentStatus.ACTIVE)
                    .orElseThrow(() -> new ApiException(
                            HttpStatus.NOT_FOUND,
                            "COMMENT_NOT_FOUND",
                            "The requested comment does not exist."));
            postAccessService.requireAccessible(reporterId, comment.getPostId());
        }
        ContentReport report = reportRepository.save(new ContentReport(
                UUID.randomUUID(),
                reporterId,
                request.resourceType(),
                request.resourceId(),
                reason,
                Instant.now()));
        return new ReportResponse(
                report.getId(),
                report.getReporterId(),
                report.getResourceType(),
                report.getResourceId(),
                report.getReason(),
                report.getStatus(),
                report.getCreatedAt());
    }
}
