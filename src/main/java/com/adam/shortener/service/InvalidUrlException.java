package com.adam.shortener.service;

public class InvalidUrlException extends RuntimeException {

    public InvalidUrlException(String url) {
        super("Invalid URL: only http and https URLs up to " + UrlValidator.MAX_LENGTH
                + " characters are allowed (got " + describe(url) + ")");
    }

    private static String describe(String url) {
        if (url == null) {
            return "null";
        }
        if (url.length() > 100) {
            return "'" + url.substring(0, 100) + "...'";
        }
        return "'" + url + "'";
    }
}
