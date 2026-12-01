package com.adam.shortener.handler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.adam.shortener.service.UrlNotFoundException;
import com.adam.shortener.service.UrlService;
import com.amazonaws.services.lambda.runtime.events.APIGatewayV2HTTPResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RedirectHandlerTest {

    @Mock
    private UrlService service;

    private RedirectHandler handler;

    @BeforeEach
    void setUp() {
        handler = new RedirectHandler(service);
    }

    @Test
    void redirectsWith302AndNoCaching() {
        when(service.resolve("aB3x9Kp")).thenReturn("https://example.com/long/path");

        APIGatewayV2HTTPResponse response = handler.handleRequest(TestEvents.withCode("aB3x9Kp"), null);

        assertEquals(302, response.getStatusCode());
        assertEquals("https://example.com/long/path", response.getHeaders().get("Location"));
        assertEquals("no-store", response.getHeaders().get("Cache-Control"));
        assertEquals("", response.getBody());
    }

    @Test
    void unknownCodeReturns404Json() throws Exception {
        when(service.resolve("missing")).thenThrow(new UrlNotFoundException("missing"));

        APIGatewayV2HTTPResponse response = handler.handleRequest(TestEvents.withCode("missing"), null);

        assertEquals(404, response.getStatusCode());
        assertEquals("application/json", response.getHeaders().get("Content-Type"));
        assertFalse(TestEvents.body(response).get("error").asText().isBlank());
    }

    @Test
    void missingPathParameterIsPassedOnAndReturns404() {
        when(service.resolve(null)).thenThrow(new UrlNotFoundException(null));

        APIGatewayV2HTTPResponse response = handler.handleRequest(TestEvents.withCode(null), null);

        assertEquals(404, response.getStatusCode());
    }

    @Test
    void unexpectedErrorReturns500() throws Exception {
        when(service.resolve(any())).thenThrow(new IllegalStateException("boom"));

        APIGatewayV2HTTPResponse response = handler.handleRequest(TestEvents.withCode("aB3x9Kp"), null);

        assertEquals(500, response.getStatusCode());
        assertEquals("Internal server error", TestEvents.body(response).get("error").asText());
    }
}
