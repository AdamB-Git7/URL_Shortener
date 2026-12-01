package com.adam.shortener.handler;

import com.adam.shortener.model.UrlMapping;

record StatsResponse(String code, String originalUrl, String createdAt, long clicks) {

    static StatsResponse of(UrlMapping mapping) {
        return new StatsResponse(mapping.getCode(), mapping.getOriginalUrl(),
                mapping.getCreatedAt().toString(), mapping.getClicks());
    }
}
