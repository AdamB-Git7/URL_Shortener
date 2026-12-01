package com.adam.shortener.handler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.adam.shortener.repo.DynamoUrlRepository;
import com.adam.shortener.repo.LocalDynamoDb;
import com.adam.shortener.service.UrlService;
import com.amazonaws.services.lambda.runtime.events.APIGatewayV2HTTPResponse;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class HandlersIntegrationTest {

    private static LocalDynamoDb dynamoDb;

    private ShortenHandler shorten;
    private RedirectHandler redirect;
    private StatsHandler stats;

    @BeforeAll
    static void startDynamoDb() {
        dynamoDb = LocalDynamoDb.start();
    }

    @AfterAll
    static void stopDynamoDb() {
        dynamoDb.close();
    }

    @BeforeEach
    void freshTableAndHandlers() {
        dynamoDb.recreateTable();
        UrlService service = new UrlService(new DynamoUrlRepository(dynamoDb.client(), LocalDynamoDb.TABLE_NAME));
        shorten = new ShortenHandler(service);
        redirect = new RedirectHandler(service);
        stats = new StatsHandler(service);
    }

    @Test
    void fullFlowShortenRedirectTwiceThenStats() throws Exception {
        String longUrl = "https://example.com/a/really/long/path?with=query&and=more";

        APIGatewayV2HTTPResponse created = shorten.handleRequest(
                TestEvents.post("{\"url\":\"" + longUrl + "\"}"), null);
        assertEquals(201, created.getStatusCode());
        JsonNode body = TestEvents.body(created);
        String code = body.get("code").asText();
        assertTrue(code.matches("[0-9a-zA-Z]{7}"));
        assertEquals("https://" + TestEvents.HOST + "/" + code, body.get("shortUrl").asText());

        for (int i = 0; i < 2; i++) {
            APIGatewayV2HTTPResponse redirected = redirect.handleRequest(TestEvents.withCode(code), null);
            assertEquals(302, redirected.getStatusCode());
            assertEquals(longUrl, redirected.getHeaders().get("Location"));
        }

        APIGatewayV2HTTPResponse statsResponse = stats.handleRequest(TestEvents.withCode(code), null);
        assertEquals(200, statsResponse.getStatusCode());
        JsonNode statsBody = TestEvents.body(statsResponse);
        assertEquals(2, statsBody.get("clicks").asLong());
        assertEquals(longUrl, statsBody.get("originalUrl").asText());
        assertEquals(body.get("createdAt").asText(), statsBody.get("createdAt").asText());
    }

    @Test
    void statusCodesForBadInput() {
        assertEquals(400, shorten.handleRequest(TestEvents.post("{\"url\":\"ftp://x.com\"}"), null).getStatusCode());
        assertEquals(400, shorten.handleRequest(TestEvents.post("garbage"), null).getStatusCode());
        assertEquals(404, redirect.handleRequest(TestEvents.withCode("nope123"), null).getStatusCode());
        assertEquals(404, redirect.handleRequest(TestEvents.withCode("favicon.ico"), null).getStatusCode());
        assertEquals(404, stats.handleRequest(TestEvents.withCode("nope123"), null).getStatusCode());
    }
}
