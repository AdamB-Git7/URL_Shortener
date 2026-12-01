package com.adam.shortener.handler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class LocalServerTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static LocalServer server;
    private static HttpClient client;
    private static String base;

    @BeforeAll
    static void startServer() throws Exception {
        server = LocalServer.start(0);
        base = "http://127.0.0.1:" + server.port();
        client = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build();
    }

    @AfterAll
    static void stopServer() {
        server.close();
        client.close();
    }

    @Test
    void shortenRedirectAndStatsOverRealHttp() throws Exception {
        String longUrl = "https://example.com/over/real/http?x=1";

        HttpResponse<String> created = send("POST", "/shorten", "{\"url\":\"" + longUrl + "\"}");
        assertEquals(201, created.statusCode());
        JsonNode body = MAPPER.readTree(created.body());
        String code = body.get("code").asText();
        assertEquals(base + "/" + code, body.get("shortUrl").asText());
        assertEquals(base + "/" + code, created.headers().firstValue("Location").orElseThrow());

        HttpResponse<String> redirected = send("GET", "/" + code, null);
        assertEquals(302, redirected.statusCode());
        assertEquals(longUrl, redirected.headers().firstValue("Location").orElseThrow());
        assertEquals("no-store", redirected.headers().firstValue("Cache-Control").orElseThrow());

        HttpResponse<String> stats = send("GET", "/stats/" + code, null);
        assertEquals(200, stats.statusCode());
        assertEquals(1, MAPPER.readTree(stats.body()).get("clicks").asLong());
        assertTrue(stats.headers().firstValue("Content-Type").orElseThrow().startsWith("application/json"));
    }

    @Test
    void homePageIsServedAtRoot() throws Exception {
        HttpResponse<String> page = send("GET", "/", null);

        assertEquals(200, page.statusCode());
        assertTrue(page.headers().firstValue("Content-Type").orElseThrow().startsWith("text/html"));
        assertTrue(page.headers().firstValue("Content-Security-Policy").isPresent());
        assertTrue(page.body().contains("<title>URL Shortener</title>"));
    }

    @Test
    void badRequestsGetTheRightStatus() throws Exception {
        assertEquals(400, send("POST", "/shorten", "{\"url\":\"ftp://example.com\"}").statusCode());
        assertEquals(400, send("POST", "/shorten", null).statusCode());
        assertEquals(405, send("GET", "/shorten", null).statusCode());
        assertEquals(405, send("DELETE", "/shorten", null).statusCode());
        assertEquals(405, send("POST", "/abc1234", "{}").statusCode());
        assertEquals(405, send("POST", "/", "{}").statusCode());
        assertEquals(404, send("GET", "/nope123", null).statusCode());
        assertEquals(404, send("GET", "/a/b", null).statusCode());
        assertEquals(404, send("GET", "/stats/", null).statusCode());
        assertEquals(404, send("GET", "/stats/nope123", null).statusCode());
        assertEquals(404, send("GET", "/stats/a/b", null).statusCode());
    }

    private static HttpResponse<String> send(String method, String path, String body) throws Exception {
        HttpRequest.BodyPublisher publisher = body == null
                ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(body);
        HttpRequest request = HttpRequest.newBuilder(URI.create(base + path))
                .method(method, publisher)
                .header("Content-Type", "application/json")
                .build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }
}
