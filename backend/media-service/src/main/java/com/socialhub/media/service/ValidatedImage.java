package com.socialhub.media.service;

public record ValidatedImage(String mimeType, long sizeBytes, int width, int height, String checksum) {}
