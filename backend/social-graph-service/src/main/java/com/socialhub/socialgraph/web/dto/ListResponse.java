package com.socialhub.socialgraph.web.dto;

import java.util.List;

public record ListResponse<T>(List<T> items) {}
