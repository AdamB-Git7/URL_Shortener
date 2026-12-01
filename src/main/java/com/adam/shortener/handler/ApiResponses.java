package com.adam.shortener.handler;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.events.APIGatewayV2HTTPResponse;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.HashMap;
import java.util.Map;

final class ApiResponses {

    private ApiResponses() {
    }

    static APIGatewayV2HTTPResponse json(int status, Object body) {
        return response(status, Map.of("Content-Type", "application/json"), Json.write(body));
    }

    static APIGatewayV2HTTPResponse created(String location, Object body) {
        Map<String, String> headers = new HashMap<>();
        headers.put("Content-Type", "application/json");
        headers.put("Location", location);
        return response(201, headers, Json.write(body));
    }

    static APIGatewayV2HTTPResponse html(String body, String contentSecurityPolicy) {
        Map<String, String> headers = new HashMap<>();
        headers.put("Content-Type", "text/html; charset=utf-8");
        headers.put("Content-Security-Policy", contentSecurityPolicy);
        headers.put("X-Content-Type-Options", "nosniff");
        headers.put("Referrer-Policy", "no-referrer");
        return response(200, headers, body);
    }

    static APIGatewayV2HTTPResponse redirect(String location) {
        return response(302, Map.of("Location", location, "Cache-Control", "no-store"), "");
    }

    static APIGatewayV2HTTPResponse error(int status, String message) {
        return json(status, new ErrorResponse(message));
    }

    static APIGatewayV2HTTPResponse serverError(Context context, Exception e) {
        log(context, "Unexpected error: " + stackTrace(e));
        return error(500, "Internal server error");
    }

    static void log(Context context, String message) {
        if (context != null && context.getLogger() != null) {
            context.getLogger().log(message);
        } else {
            System.err.println(message);
        }
    }

    private static APIGatewayV2HTTPResponse response(int status, Map<String, String> headers, String body) {
        APIGatewayV2HTTPResponse response = new APIGatewayV2HTTPResponse();
        response.setStatusCode(status);
        response.setHeaders(headers);
        response.setBody(body);
        return response;
    }

    private static String stackTrace(Exception e) {
        StringWriter writer = new StringWriter();
        e.printStackTrace(new PrintWriter(writer));
        return writer.toString();
    }
}
