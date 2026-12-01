package com.adam.shortener.handler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.adam.shortener.model.UrlMapping;
import com.adam.shortener.service.CodeGenerationException;
import com.adam.shortener.service.InvalidUrlException;
import com.adam.shortener.service.UrlService;
import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.LambdaLogger;
import com.amazonaws.services.lambda.runtime.events.APIGatewayV2HTTPEvent;
import com.amazonaws.services.lambda.runtime.events.APIGatewayV2HTTPResponse;
import com.fasterxml.jackson.databind.JsonNode;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ShortenHandlerTest {

    private static final String URL = "https://example.com/long/path";
    private static final Instant NOW = Instant.parse("2026-11-30T12:00:00Z");

    @Mock
    private UrlService service;

    private ShortenHandler handler;

    @BeforeEach
    void setUp() {
        handler = new ShortenHandler(service);
    }

    @Test
    void returns201WithShortLink() throws Exception {
        when(service.shorten(URL)).thenReturn(new UrlMapping("aB3x9Kp", URL, NOW));

        APIGatewayV2HTTPResponse response = handler.handleRequest(TestEvents.post("{\"url\":\"" + URL + "\"}"), null);

        assertEquals(201, response.getStatusCode());
        String shortUrl = "https://" + TestEvents.HOST + "/aB3x9Kp";
        assertEquals(shortUrl, response.getHeaders().get("Location"));
        assertEquals("application/json", response.getHeaders().get("Content-Type"));
        JsonNode body = TestEvents.body(response);
        assertEquals("aB3x9Kp", body.get("code").asText());
        assertEquals(shortUrl, body.get("shortUrl").asText());
        assertEquals(URL, body.get("originalUrl").asText());
        assertEquals("2026-11-30T12:00:00Z", body.get("createdAt").asText());
    }

    @Test
    void usesForwardedProtocolAndHostWithPort() throws Exception {
        when(service.shorten(URL)).thenReturn(new UrlMapping("aB3x9Kp", URL, NOW));
        APIGatewayV2HTTPEvent event = TestEvents.post("{\"url\":\"" + URL + "\"}");
        event.setHeaders(Map.of("Host", "localhost:3000", "X-Forwarded-Proto", "http"));

        APIGatewayV2HTTPResponse response = handler.handleRequest(event, null);

        assertEquals("http://localhost:3000/aB3x9Kp", TestEvents.body(response).get("shortUrl").asText());
    }

    @Test
    void fallsBackToRequestContextDomainName() throws Exception {
        when(service.shorten(URL)).thenReturn(new UrlMapping("aB3x9Kp", URL, NOW));
        APIGatewayV2HTTPEvent event = TestEvents.post("{\"url\":\"" + URL + "\"}");
        event.setHeaders(null);
        APIGatewayV2HTTPEvent.RequestContext requestContext = new APIGatewayV2HTTPEvent.RequestContext();
        requestContext.setDomainName("short.example.com");
        event.setRequestContext(requestContext);

        APIGatewayV2HTTPResponse response = handler.handleRequest(event, null);

        assertEquals("https://short.example.com/aB3x9Kp", TestEvents.body(response).get("shortUrl").asText());
    }

    @Test
    void returnsRelativeLinkWhenHostIsUnknown() throws Exception {
        when(service.shorten(URL)).thenReturn(new UrlMapping("aB3x9Kp", URL, NOW));
        APIGatewayV2HTTPEvent event = TestEvents.post("{\"url\":\"" + URL + "\"}");
        event.setHeaders(null);

        APIGatewayV2HTTPResponse response = handler.handleRequest(event, null);

        assertEquals("/aB3x9Kp", TestEvents.body(response).get("shortUrl").asText());
    }

    @Test
    void decodesBase64Body() {
        when(service.shorten(URL)).thenReturn(new UrlMapping("aB3x9Kp", URL, NOW));
        String json = "{\"url\":\"" + URL + "\"}";
        APIGatewayV2HTTPEvent event = TestEvents.post(
                Base64.getEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8)));
        event.setIsBase64Encoded(true);

        APIGatewayV2HTTPResponse response = handler.handleRequest(event, null);

        assertEquals(201, response.getStatusCode());
        verify(service).shorten(URL);
    }

    @Test
    void rejectsInvalidBase64Body() throws Exception {
        APIGatewayV2HTTPEvent event = TestEvents.post("%%% not base64 %%%");
        event.setIsBase64Encoded(true);

        APIGatewayV2HTTPResponse response = handler.handleRequest(event, null);

        assertEquals(400, response.getStatusCode());
        verifyNoInteractions(service);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "\n\t"})
    void missingBodyGetsAClearMessage(String body) throws Exception {
        APIGatewayV2HTTPResponse response = handler.handleRequest(TestEvents.post(body), null);

        assertEquals(400, response.getStatusCode());
        assertEquals("Request body is required", TestEvents.body(response).get("error").asText());
        verifyNoInteractions(service);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {
            "   ",
            "not json",
            "{\"url\":",
            "{}",
            "{\"link\":\"https://example.com\"}",
            "{\"url\":123}",
            "{\"url\":null}",
            "{\"url\":[\"https://example.com\"]}",
            "[\"https://example.com\"]",
            "\"https://example.com\""
    })
    void rejectsMissingOrMalformedBody(String body) throws Exception {
        APIGatewayV2HTTPResponse response = handler.handleRequest(TestEvents.post(body), null);

        assertEquals(400, response.getStatusCode());
        assertFalse(TestEvents.body(response).get("error").asText().isBlank());
        verifyNoInteractions(service);
    }

    @Test
    void invalidUrlReturns400WithReason() throws Exception {
        when(service.shorten("ftp://example.com")).thenThrow(new InvalidUrlException("ftp://example.com"));

        APIGatewayV2HTTPResponse response = handler.handleRequest(
                TestEvents.post("{\"url\":\"ftp://example.com\"}"), null);

        assertEquals(400, response.getStatusCode());
        assertTrue(TestEvents.body(response).get("error").asText().contains("http and https"));
    }

    @Test
    void codeGenerationFailureReturns503() {
        when(service.shorten(URL)).thenThrow(new CodeGenerationException(5));

        APIGatewayV2HTTPResponse response = handler.handleRequest(
                TestEvents.post("{\"url\":\"" + URL + "\"}"), null);

        assertEquals(503, response.getStatusCode());
    }

    @Test
    void unexpectedErrorReturns500WithoutLeakingDetailsAndIsLogged() throws Exception {
        when(service.shorten(any())).thenThrow(new IllegalStateException("secret table name urls-prod"));
        Context context = mock(Context.class);
        LambdaLogger logger = mock(LambdaLogger.class);
        when(context.getLogger()).thenReturn(logger);

        APIGatewayV2HTTPResponse response = handler.handleRequest(
                TestEvents.post("{\"url\":\"" + URL + "\"}"), context);

        assertEquals(500, response.getStatusCode());
        assertEquals("Internal server error", TestEvents.body(response).get("error").asText());
        assertFalse(response.getBody().contains("secret"));
        verify(logger).log(contains("secret table name urls-prod"));
    }
}
