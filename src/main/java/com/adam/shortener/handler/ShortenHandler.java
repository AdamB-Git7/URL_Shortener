package com.adam.shortener.handler;

import com.adam.shortener.model.UrlMapping;
import com.adam.shortener.service.CodeGenerationException;
import com.adam.shortener.service.InvalidUrlException;
import com.adam.shortener.service.UrlService;
import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestHandler;
import com.amazonaws.services.lambda.runtime.events.APIGatewayV2HTTPEvent;
import com.amazonaws.services.lambda.runtime.events.APIGatewayV2HTTPResponse;
import com.fasterxml.jackson.databind.JsonNode;

public class ShortenHandler implements RequestHandler<APIGatewayV2HTTPEvent, APIGatewayV2HTTPResponse> {

    private final UrlService service;

    public ShortenHandler() {
        this(AppContext.urlService());
    }

    public ShortenHandler(UrlService service) {
        this.service = service;
    }

    @Override
    public APIGatewayV2HTTPResponse handleRequest(APIGatewayV2HTTPEvent event, Context context) {
        try {
            UrlMapping mapping = service.shorten(readUrl(event));
            String shortUrl = Requests.baseUrl(event) + "/" + mapping.getCode();
            return ApiResponses.created(shortUrl, ShortenResponse.of(mapping, shortUrl));
        } catch (BadRequestException | InvalidUrlException e) {
            return ApiResponses.error(400, e.getMessage());
        } catch (CodeGenerationException e) {
            ApiResponses.log(context, e.getMessage());
            return ApiResponses.error(503, "Could not create a short link right now, please try again");
        } catch (RuntimeException e) {
            return ApiResponses.serverError(context, e);
        }
    }

    private static String readUrl(APIGatewayV2HTTPEvent event) {
        JsonNode json = Json.read(Requests.body(event));
        JsonNode url = json.get("url");
        if (url == null || !url.isTextual()) {
            throw new BadRequestException("Request body must be JSON like {\"url\": \"https://example.com\"}");
        }
        return url.asText();
    }
}
