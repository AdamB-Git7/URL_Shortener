package com.adam.shortener.handler;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import org.junit.jupiter.api.Test;

class AppContextTest {

    @Test
    void createsServiceFromEnvironment() {
        Map<String, String> env = Map.of(
                "TABLE_NAME", "urls",
                "AWS_REGION", "us-east-1",
                "DYNAMODB_ENDPOINT", "http://localhost:8000");

        assertNotNull(AppContext.create(env));
    }

    @Test
    void failsClearlyWhenTableNameIsMissing() {
        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> AppContext.create(Map.of("AWS_REGION", "us-east-1")));

        assertTrue(error.getMessage().contains("TABLE_NAME"));
    }

    @Test
    void failsClearlyWhenTableNameIsBlank() {
        assertThrows(IllegalStateException.class,
                () -> AppContext.create(Map.of("TABLE_NAME", " ", "AWS_REGION", "us-east-1")));
    }
}
