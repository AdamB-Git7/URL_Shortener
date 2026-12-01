package com.adam.shortener.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.adam.shortener.model.UrlMapping;
import com.adam.shortener.repo.DynamoUrlRepository;
import com.adam.shortener.repo.LocalDynamoDb;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Random;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class UrlServiceIntegrationTest {

    private static final Instant NOW = Instant.parse("2026-11-30T12:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private static LocalDynamoDb dynamoDb;

    private DynamoUrlRepository repository;

    @BeforeAll
    static void startDynamoDb() {
        dynamoDb = LocalDynamoDb.start();
    }

    @AfterAll
    static void stopDynamoDb() {
        dynamoDb.close();
    }

    @BeforeEach
    void freshTable() {
        dynamoDb.recreateTable();
        repository = new DynamoUrlRepository(dynamoDb.client(), LocalDynamoDb.TABLE_NAME);
    }

    @Test
    void shortenResolveAndStatsWorkEndToEnd() {
        UrlService service = new UrlService(repository);

        UrlMapping created = service.shorten("https://example.com/very/long/path");
        String code = created.getCode();

        assertEquals("https://example.com/very/long/path", service.resolve(code));
        assertEquals("https://example.com/very/long/path", service.resolve(code));
        UrlMapping stats = service.stats(code);
        assertEquals(2, stats.getClicks());
        assertEquals(created.getCreatedAt(), stats.getCreatedAt());
    }

    @Test
    void realCollisionIsRetriedWithANewCode() {
        UrlService first = serviceWithSeed(7);
        UrlService second = serviceWithSeed(7);

        String firstCodeForSeed = new CodeGenerator(new Random(7), CodeGenerator.DEFAULT_LENGTH).generate();

        UrlMapping a = first.shorten("https://first.com");
        UrlMapping b = second.shorten("https://second.com");

        assertEquals(firstCodeForSeed, a.getCode());
        assertNotEquals(a.getCode(), b.getCode());
        assertEquals("https://first.com", first.resolve(a.getCode()));
        assertEquals("https://second.com", second.resolve(b.getCode()));
    }

    @Test
    void unknownCodeIsNotFound() {
        UrlService service = new UrlService(repository);

        assertThrows(UrlNotFoundException.class, () -> service.resolve("nope123"));
        assertThrows(UrlNotFoundException.class, () -> service.stats("nope123"));
    }

    private UrlService serviceWithSeed(long seed) {
        CodeGenerator generator = new CodeGenerator(new Random(seed), CodeGenerator.DEFAULT_LENGTH);
        return new UrlService(repository, generator, new UrlValidator(), CLOCK, UrlService.DEFAULT_MAX_ATTEMPTS);
    }
}
