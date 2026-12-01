package com.adam.shortener.handler;

import com.amazonaws.services.lambda.runtime.events.APIGatewayV2HTTPEvent;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;

final class Requests {

    private Requests() {
    }

    static String header(APIGatewayV2HTTPEvent event, String name) {
        Map<String, String> headers = event.getHeaders();
        if (headers == null) {
            return null;
        }
        for (Map.Entry<String, String> entry : headers.entrySet()) {
            if (name.equalsIgnoreCase(entry.getKey())) {
                return entry.getValue();
            }
        }
        return null;
    }

    static String pathParameter(APIGatewayV2HTTPEvent event, String name) {
        Map<String, String> parameters = event.getPathParameters();
        return parameters == null ? null : parameters.get(name);
    }

    static String body(APIGatewayV2HTTPEvent event) {
        String body = event.getBody();
        if (body == null || body.isBlank()) {
            throw new BadRequestException("Request body is required");
        }
        if (event.getIsBase64Encoded()) {
            try {
                return new String(Base64.getDecoder().decode(body), StandardCharsets.UTF_8);
            } catch (IllegalArgumentException e) {
                throw new BadRequestException("Request body is not valid base64");
            }
        }
        return body;
    }

    static String baseUrl(APIGatewayV2HTTPEvent event) {
        String host = header(event, "host");
        if (isBlank(host) && event.getRequestContext() != null) {
            host = event.getRequestContext().getDomainName();
        }
        if (isBlank(host)) {
            return "";
        }
        String protocol = header(event, "x-forwarded-proto");
        if (isBlank(protocol)) {
            protocol = "https";
        }
        return protocol + "://" + host;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
