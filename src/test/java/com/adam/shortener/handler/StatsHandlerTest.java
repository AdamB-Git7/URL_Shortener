package com.adam.shortener.handler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.adam.shortener.model.UrlMapping;
import com.adam.shortener.service.UrlNotFoundException;
import com.adam.shortener.service.UrlService;
import com.amazonaws.services.lambda.runtime.events.APIGatewayV2HTTPResponse;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class StatsHandlerTest {

    @Mock
    private UrlService service;

    private StatsHandler handler;

    @BeforeEach
    void setUp() {
        handler = new StatsHandler(service);
    }

    @Test
    void returnsStatsAsJson() throws Exception {
        UrlMapping mapping = new UrlMapping("aB3x9Kp", "https://example.com", Instant.parse("2026-11-30T12:00:00Z"));
        mapping.setClicks(42);
        when(service.stats("aB3x9Kp")).thenReturn(mapping);

        APIGatewayV2HTTPResponse response = handler.handleRequest(TestEvents.withCode("aB3x9Kp"), null);

        assertEquals(200, response.getStatusCode());
        assertEquals("application/json", response.getHeaders().get("Content-Type"));
        JsonNode body = TestEvents.body(response);
        assertEquals("aB3x9Kp", body.get("code").asText());
        assertEquals("https://example.com", body.get("originalUrl").asText());
        assertEquals("2026-11-30T12:00:00Z", body.get("createdAt").asText());
        assertEquals(42, body.get("clicks").asLong());
        assertEquals(4, body.size());
    }

    @Test
    void unknownCodeReturns404() {
        when(service.stats("missing")).thenThrow(new UrlNotFoundException("missing"));

        APIGatewayV2HTTPResponse response = handler.handleRequest(TestEvents.withCode("missing"), null);

        assertEquals(404, response.getStatusCode());
    }

    @Test
    void unexpectedErrorReturns500() {
        when(service.stats(any())).thenThrow(new IllegalStateException("boom"));

        APIGatewayV2HTTPResponse response = handler.handleRequest(TestEvents.withCode("aB3x9Kp"), null);

        assertEquals(500, response.getStatusCode());
    }
}
