package com.adam.shortener.handler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.amazonaws.services.lambda.runtime.events.APIGatewayV2HTTPEvent;
import com.amazonaws.services.lambda.runtime.events.APIGatewayV2HTTPResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import org.junit.jupiter.api.Test;

class HomeHandlerTest {

    private final APIGatewayV2HTTPResponse response =
            new HomeHandler().handleRequest(new APIGatewayV2HTTPEvent(), null);

    @Test
    void servesTheHtmlPage() {
        assertEquals(200, response.getStatusCode());
        assertEquals("text/html; charset=utf-8", response.getHeaders().get("Content-Type"));
        assertTrue(response.getBody().startsWith("<!doctype html>"));
        assertTrue(response.getBody().contains("id=\"shorten-form\""));
        assertTrue(response.getBody().contains("fetch(\"/shorten\""));
        assertTrue(response.getBody().contains("fetch(\"/stats/\""));
    }

    @Test
    void sendsSecurityHeaders() {
        assertEquals("nosniff", response.getHeaders().get("X-Content-Type-Options"));
        assertEquals("no-referrer", response.getHeaders().get("Referrer-Policy"));
        String policy = response.getHeaders().get("Content-Security-Policy");
        assertTrue(policy.startsWith("default-src 'none'"));
        assertTrue(policy.contains("connect-src 'self'"));
        assertTrue(policy.contains("frame-ancestors 'none'"));
        assertFalse(policy.contains("unsafe-inline"));
    }

    @Test
    void policyAllowsExactlyThePagesOwnScriptAndStyle() throws Exception {
        String html = response.getBody();
        String policy = response.getHeaders().get("Content-Security-Policy");

        assertTrue(policy.contains("script-src " + sha256(between(html, "<script>", "</script>")) + ";"));
        assertTrue(policy.contains("style-src " + sha256(between(html, "<style>", "</style>")) + ";"));
    }

    @Test
    void hashMatchesKnownSha256Value() {
        assertEquals("'sha256-47DEQpj8HBSa+/TImW+5JCeuQeRkm5NMpJWZG3hSuFU='", HomeHandler.Page.hashOf(""));
        assertNotEquals(HomeHandler.Page.hashOf("a"), HomeHandler.Page.hashOf("b"));
    }

    @Test
    void windowsLineEndingsAreNormalizedBeforeHashingLikeBrowsersDo() {
        HomeHandler.Page page = HomeHandler.Page.of("<style>a\r\nb</style>\r\n<script>c\rd</script>");

        assertFalse(page.html().contains("\r"));
        assertTrue(page.contentSecurityPolicy().contains("script-src " + HomeHandler.Page.hashOf("c\nd") + ";"));
        assertTrue(page.contentSecurityPolicy().contains("style-src " + HomeHandler.Page.hashOf("a\nb") + ";"));
    }

    @Test
    void servedPageHasNoCarriageReturns() {
        assertFalse(response.getBody().contains("\r"));
    }

    @Test
    void pageNeverUsesInnerHtmlOrHtmlComments() {
        assertFalse(response.getBody().contains("innerHTML"));
        assertFalse(response.getBody().contains("<!--"));
    }

    @Test
    void innerRejectsMissingOrDuplicateBlocks() {
        assertThrows(IllegalStateException.class, () -> HomeHandler.Page.inner("<p>no script</p>", "script"));
        assertThrows(IllegalStateException.class,
                () -> HomeHandler.Page.inner("<script>a</script><script>b</script>", "script"));
        assertEquals("a", HomeHandler.Page.inner("<script>a</script>", "script"));
    }

    @Test
    void missingPageResourceFailsClearly() {
        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> HomeHandler.Page.load("/does-not-exist.html"));

        assertTrue(error.getMessage().contains("missing"));
    }

    private static String between(String text, String open, String close) {
        int start = text.indexOf(open) + open.length();
        return text.substring(start, text.indexOf(close, start));
    }

    private static String sha256(String content) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(content.getBytes(StandardCharsets.UTF_8));
        return "'sha256-" + Base64.getEncoder().encodeToString(digest) + "'";
    }
}
