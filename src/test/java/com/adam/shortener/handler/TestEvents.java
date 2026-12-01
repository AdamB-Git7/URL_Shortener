package com.adam.shortener.handler;

import com.amazonaws.services.lambda.runtime.events.APIGatewayV2HTTPEvent;
import com.amazonaws.services.lambda.runtime.events.APIGatewayV2HTTPResponse;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.HashMap;
import java.util.Map;

final class TestEvents {

    static final String HOST = "abc123.execute-api.us-east-1.amazonaws.com";

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private TestEvents() {
    }

    static APIGatewayV2HTTPEvent post(String body) {
        APIGatewayV2HTTPEvent event = new APIGatewayV2HTTPEvent();
        event.setBody(body);
        event.setHeaders(new HashMap<>(Map.of("host", HOST)));
        return event;
    }

    static APIGatewayV2HTTPEvent withCode(String code) {
        APIGatewayV2HTTPEvent event = new APIGatewayV2HTTPEvent();
        event.setHeaders(new HashMap<>(Map.of("host", HOST)));
        if (code != null) {
            event.setPathParameters(Map.of("code", code));
        }
        return event;
    }

    static JsonNode body(APIGatewayV2HTTPResponse response) throws Exception {
        return MAPPER.readTree(response.getBody());
    }
}
