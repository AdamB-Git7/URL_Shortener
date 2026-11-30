package com.adam.shortener.model;

import java.time.Instant;
import java.util.Objects;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbBean;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbPartitionKey;

@DynamoDbBean
public class UrlMapping {

    private String code;
    private String originalUrl;
    private Instant createdAt;
    private long clicks;

    public UrlMapping() {
    }

    public UrlMapping(String code, String originalUrl, Instant createdAt) {
        this.code = code;
        this.originalUrl = originalUrl;
        this.createdAt = createdAt;
        this.clicks = 0;
    }

    @DynamoDbPartitionKey
    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getOriginalUrl() {
        return originalUrl;
    }

    public void setOriginalUrl(String originalUrl) {
        this.originalUrl = originalUrl;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public long getClicks() {
        return clicks;
    }

    public void setClicks(long clicks) {
        this.clicks = clicks;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof UrlMapping that)) {
            return false;
        }
        return clicks == that.clicks
                && Objects.equals(code, that.code)
                && Objects.equals(originalUrl, that.originalUrl)
                && Objects.equals(createdAt, that.createdAt);
    }

    @Override
    public int hashCode() {
        return Objects.hash(code, originalUrl, createdAt, clicks);
    }

    @Override
    public String toString() {
        return "UrlMapping{code='" + code + "', originalUrl='" + originalUrl
                + "', createdAt=" + createdAt + ", clicks=" + clicks + "}";
    }
}
