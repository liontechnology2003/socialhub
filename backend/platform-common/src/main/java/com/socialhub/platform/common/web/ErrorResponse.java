package com.socialhub.platform.common.web;

import java.time.Instant;
import java.util.List;
import org.slf4j.MDC;

/** Standard error body (SRS §10.4). */
public record ErrorResponse(
        String code, String message, String traceId, Instant timestamp, List<String> details) {

    public static ErrorResponse of(String code, String message, List<String> details) {
        String traceId = MDC.get(CorrelationIdFilter.MDC_KEY);
        return new ErrorResponse(
                code,
                message,
                traceId == null ? "unknown" : traceId,
                Instant.now(),
                details == null ? List.of() : List.copyOf(details));
    }
}
