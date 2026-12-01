package com.adam.shortener.handler;

import com.adam.shortener.model.UrlMapping;

record ShortenResponse(String code, String shortUrl, String originalUrl, String createdAt) {

    static ShortenResponse of(UrlMapping mapping, String shortUrl) {
        return new ShortenResponse(mapping.getCode(), shortUrl, mapping.getOriginalUrl(),
                mapping.getCreatedAt().toString());
    }
}
