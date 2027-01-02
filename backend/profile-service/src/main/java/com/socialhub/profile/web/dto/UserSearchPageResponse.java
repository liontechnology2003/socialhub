package com.socialhub.profile.web.dto;

import java.util.List;
import org.springframework.data.domain.Page;

/** Stable page envelope for user search results. */
public record UserSearchPageResponse(
        List<UserSearchResponse> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean last) {

    public static UserSearchPageResponse from(Page<UserSearchResponse> result) {
        return new UserSearchPageResponse(
                result.getContent(),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages(),
                result.isLast());
    }
}
