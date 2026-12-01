package com.adam.shortener.handler;

import com.adam.shortener.repo.DynamoUrlRepository;
import com.adam.shortener.service.UrlService;
import java.net.URI;
import java.util.Map;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.DynamoDbClientBuilder;

public final class AppContext {

    private AppContext() {
    }

    public static UrlService urlService() {
        return Holder.URL_SERVICE;
    }

    static UrlService create(Map<String, String> env) {
        String tableName = env.get("TABLE_NAME");
        if (tableName == null || tableName.isBlank()) {
            throw new IllegalStateException("TABLE_NAME environment variable is not set");
        }
        DynamoDbClientBuilder builder = DynamoDbClient.builder()
                .httpClient(UrlConnectionHttpClient.create());
        String region = env.get("AWS_REGION");
        if (region != null && !region.isBlank()) {
            builder.region(Region.of(region));
        }
        String endpoint = env.get("DYNAMODB_ENDPOINT");
        if (endpoint != null && !endpoint.isBlank()) {
            builder.endpointOverride(URI.create(endpoint));
        }
        return new UrlService(new DynamoUrlRepository(builder.build(), tableName));
    }

    private static final class Holder {
        private static final UrlService URL_SERVICE = create(System.getenv());
    }
}
