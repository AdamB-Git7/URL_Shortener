package com.adam.shortener.repo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.adam.shortener.model.UrlMapping;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class DynamoUrlRepositoryIntegrationTest {

    private static final Instant CREATED = Instant.parse("2026-11-30T12:00:00.123456789Z");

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
    void savedMappingCanBeFoundWithAllFields() {
        UrlMapping mapping = new UrlMapping("aB3x9Kp", "https://example.com/a?b=c", CREATED);

        assertTrue(repository.saveIfAbsent(mapping));

        assertEquals(Optional.of(mapping), repository.findByCode("aB3x9Kp"));
    }

    @Test
    void saveIfAbsentRefusesToOverwriteExistingCode() {
        UrlMapping original = new UrlMapping("aB3x9Kp", "https://original.com", CREATED);
        UrlMapping intruder = new UrlMapping("aB3x9Kp", "https://intruder.com", CREATED.plusSeconds(60));
        repository.saveIfAbsent(original);

        boolean saved = repository.saveIfAbsent(intruder);

        assertFalse(saved);
        assertEquals(Optional.of(original), repository.findByCode("aB3x9Kp"));
    }

    @Test
    void codesAreCaseSensitive() {
        repository.saveIfAbsent(new UrlMapping("abc", "https://lower.com", CREATED));

        assertTrue(repository.saveIfAbsent(new UrlMapping("ABC", "https://upper.com", CREATED)));
        assertEquals("https://lower.com", repository.findByCode("abc").orElseThrow().getOriginalUrl());
        assertEquals("https://upper.com", repository.findByCode("ABC").orElseThrow().getOriginalUrl());
    }

    @Test
    void findByCodeReturnsEmptyForUnknownCode() {
        assertEquals(Optional.empty(), repository.findByCode("missing"));
    }

    @Test
    void incrementClicksAddsOneAndReturnsUpdatedMapping() {
        repository.saveIfAbsent(new UrlMapping("aB3x9Kp", "https://example.com", CREATED));

        UrlMapping updated = repository.incrementClicks("aB3x9Kp").orElseThrow();

        assertEquals(1, updated.getClicks());
        assertEquals("https://example.com", updated.getOriginalUrl());
        assertEquals(CREATED, updated.getCreatedAt());
        assertEquals(1, repository.findByCode("aB3x9Kp").orElseThrow().getClicks());
    }

    @Test
    void repeatedIncrementsAccumulate() {
        repository.saveIfAbsent(new UrlMapping("aB3x9Kp", "https://example.com", CREATED));

        for (int i = 0; i < 3; i++) {
            repository.incrementClicks("aB3x9Kp");
        }

        assertEquals(3, repository.findByCode("aB3x9Kp").orElseThrow().getClicks());
    }

    @Test
    void incrementClicksOnUnknownCodeReturnsEmptyAndCreatesNothing() {
        assertEquals(Optional.empty(), repository.incrementClicks("missing"));

        assertEquals(Optional.empty(), repository.findByCode("missing"));
    }

    @Test
    void concurrentClicksAreAllCounted() throws Exception {
        repository.saveIfAbsent(new UrlMapping("aB3x9Kp", "https://example.com", CREATED));
        int threads = 8;
        int clicksPerThread = 25;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            List<Callable<Void>> tasks = new ArrayList<>();
            for (int t = 0; t < threads; t++) {
                tasks.add(() -> {
                    for (int i = 0; i < clicksPerThread; i++) {
                        repository.incrementClicks("aB3x9Kp");
                    }
                    return null;
                });
            }
            for (Future<Void> result : pool.invokeAll(tasks)) {
                result.get();
            }
        } finally {
            pool.shutdownNow();
        }

        assertEquals(threads * clicksPerThread, repository.findByCode("aB3x9Kp").orElseThrow().getClicks());
    }

    @Test
    void constructorRejectsMissingClientOrTableName() {
        assertThrows(IllegalArgumentException.class, () -> new DynamoUrlRepository(null, "urls"));
        assertThrows(IllegalArgumentException.class, () -> new DynamoUrlRepository(dynamoDb.client(), null));
        assertThrows(IllegalArgumentException.class, () -> new DynamoUrlRepository(dynamoDb.client(), " "));
    }
}
