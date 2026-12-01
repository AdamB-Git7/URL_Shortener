package com.adam.shortener.handler;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestHandler;
import com.amazonaws.services.lambda.runtime.events.APIGatewayV2HTTPEvent;
import com.amazonaws.services.lambda.runtime.events.APIGatewayV2HTTPResponse;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;

public class HomeHandler implements RequestHandler<APIGatewayV2HTTPEvent, APIGatewayV2HTTPResponse> {

    static final String PAGE_RESOURCE = "/index.html";

    private static final Page PAGE = Page.load(PAGE_RESOURCE);

    @Override
    public APIGatewayV2HTTPResponse handleRequest(APIGatewayV2HTTPEvent event, Context context) {
        return ApiResponses.html(PAGE.html(), PAGE.contentSecurityPolicy());
    }

    record Page(String html, String contentSecurityPolicy) {

        static Page load(String resource) {
            return of(read(resource));
        }

        static Page of(String rawHtml) {
            String html = rawHtml.replace("\r\n", "\n").replace('\r', '\n');
            String policy = "default-src 'none'"
                    + "; script-src " + hashOf(inner(html, "script"))
                    + "; style-src " + hashOf(inner(html, "style"))
                    + "; connect-src 'self'"
                    + "; img-src 'self'"
                    + "; base-uri 'none'"
                    + "; form-action 'none'"
                    + "; frame-ancestors 'none'";
            return new Page(html, policy);
        }

        static String inner(String html, String tag) {
            String open = "<" + tag + ">";
            String close = "</" + tag + ">";
            int start = html.indexOf(open);
            int end = html.indexOf(close);
            if (start < 0 || end < start) {
                throw new IllegalStateException("Page must contain one <" + tag + "> block");
            }
            if (html.indexOf(open, start + 1) >= 0) {
                throw new IllegalStateException("Page must contain only one <" + tag + "> block");
            }
            return html.substring(start + open.length(), end);
        }

        static String hashOf(String content) {
            try {
                byte[] digest = MessageDigest.getInstance("SHA-256").digest(content.getBytes(StandardCharsets.UTF_8));
                return "'sha256-" + Base64.getEncoder().encodeToString(digest) + "'";
            } catch (NoSuchAlgorithmException e) {
                throw new IllegalStateException("SHA-256 is not available", e);
            }
        }

        private static String read(String resource) {
            try (InputStream in = HomeHandler.class.getResourceAsStream(resource)) {
                if (in == null) {
                    throw new IllegalStateException(resource + " is missing from the jar");
                }
                return new String(in.readAllBytes(), StandardCharsets.UTF_8);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
    }
}
