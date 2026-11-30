package com.adam.shortener.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.enhanced.dynamodb.TableMetadata;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;

class UrlMappingTest {

    private static final Instant CREATED = Instant.parse("2026-11-30T12:00:00Z");

    @Test
    void newMappingStartsWithZeroClicks() {
        UrlMapping mapping = new UrlMapping("aB3x9Kp", "https://example.com", CREATED);

        assertEquals("aB3x9Kp", mapping.getCode());
        assertEquals("https://example.com", mapping.getOriginalUrl());
        assertEquals(CREATED, mapping.getCreatedAt());
        assertEquals(0, mapping.getClicks());
    }

    @Test
    void mappingsWithSameFieldsAreEqual() {
        UrlMapping first = new UrlMapping("aB3x9Kp", "https://example.com", CREATED);
        UrlMapping second = new UrlMapping("aB3x9Kp", "https://example.com", CREATED);

        assertEquals(first, second);
        assertEquals(first.hashCode(), second.hashCode());
    }

    @Test
    void mappingsWithDifferentClicksAreNotEqual() {
        UrlMapping first = new UrlMapping("aB3x9Kp", "https://example.com", CREATED);
        UrlMapping second = new UrlMapping("aB3x9Kp", "https://example.com", CREATED);
        second.setClicks(5);

        assertNotEquals(first, second);
    }

    @Test
    void dynamoDbSchemaUsesCodeAsPartitionKey() {
        TableSchema<UrlMapping> schema = TableSchema.fromBean(UrlMapping.class);
        TableMetadata metadata = schema.tableMetadata();

        assertEquals("code", metadata.primaryPartitionKey());
        assertEquals(
                List.of("clicks", "code", "createdAt", "originalUrl"),
                schema.attributeNames().stream().sorted().toList());
    }

    @Test
    void dynamoDbSchemaRoundTripsAllFields() {
        TableSchema<UrlMapping> schema = TableSchema.fromBean(UrlMapping.class);
        UrlMapping original = new UrlMapping("aB3x9Kp", "https://example.com", CREATED);
        original.setClicks(12);

        UrlMapping copy = schema.mapToItem(schema.itemToMap(original, false));

        assertEquals(original, copy);
    }
}
