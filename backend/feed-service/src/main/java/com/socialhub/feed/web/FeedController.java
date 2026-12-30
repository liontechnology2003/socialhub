package com.socialhub.feed.web;

import com.socialhub.feed.service.FeedQueryService;
import com.socialhub.feed.web.dto.FeedPageResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/feed")
public class FeedController {

    private final FeedQueryService feedQueryService;

    public FeedController(FeedQueryService feedQueryService) {
        this.feedQueryService = feedQueryService;
    }

    @GetMapping
    public FeedPageResponse getFeed(
            @RequestParam(required = false) String cursor,
            @RequestParam(required = false) Integer limit) {
        return feedQueryService.getFeed(cursor, limit);
    }
}
