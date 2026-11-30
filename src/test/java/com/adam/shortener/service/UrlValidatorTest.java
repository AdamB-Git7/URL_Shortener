package com.adam.shortener.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class UrlValidatorTest {

    private final UrlValidator validator = new UrlValidator();

    @ParameterizedTest
    @ValueSource(strings = {
            "http://example.com",
            "https://example.com",
            "https://example.com/",
            "https://example.com/some/long/path?query=1&other=two#section",
            "HTTPS://EXAMPLE.COM",
            "Http://Example.com/Path",
            "https://sub.domain.example.co.uk:8443/a/b",
            "http://localhost:3000/test",
            "http://192.168.0.1/admin",
            "https://example.com/path%20with%20encoded%20spaces"
    })
    void acceptsHttpAndHttpsUrls(String url) {
        assertTrue(validator.isValid(url), () -> "should accept: " + url);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {
            "   ",
            "example.com",
            "www.example.com/path",
            "ftp://example.com/file.txt",
            "file:///etc/passwd",
            "javascript:alert(1)",
            "mailto:someone@example.com",
            "data:text/html,hello",
            "http://",
            "https://",
            "https:///no-host",
            "http://exa mple.com",
            " https://example.com",
            "https://example.com ",
            "https://example.com/\n",
            "://example.com",
            "https//example.com"
    })
    void rejectsInvalidOrNonHttpUrls(String url) {
        assertFalse(validator.isValid(url), () -> "should reject: " + url);
    }

    @Test
    void acceptsUrlAtMaxLength() {
        String url = urlOfLength(UrlValidator.MAX_LENGTH);

        assertTrue(validator.isValid(url));
    }

    @Test
    void rejectsUrlOneCharacterOverMaxLength() {
        String url = urlOfLength(UrlValidator.MAX_LENGTH + 1);

        assertFalse(validator.isValid(url));
    }

    private static String urlOfLength(int length) {
        String prefix = "https://example.com/";
        return prefix + "a".repeat(length - prefix.length());
    }
}
