package com.adam.shortener.handler;

import com.adam.shortener.service.UrlNotFoundException;
import com.adam.shortener.service.UrlService;
import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestHandler;
import com.amazonaws.services.lambda.runtime.events.APIGatewayV2HTTPEvent;
import com.amazonaws.services.lambda.runtime.events.APIGatewayV2HTTPResponse;

public class StatsHandler implements RequestHandler<APIGatewayV2HTTPEvent, APIGatewayV2HTTPResponse> {

    private final UrlService service;

    public StatsHandler() {
        this(AppContext.urlService());
    }

    public StatsHandler(UrlService service) {
        this.service = service;
    }

    @Override
    public APIGatewayV2HTTPResponse handleRequest(APIGatewayV2HTTPEvent event, Context context) {
        try {
            return ApiResponses.json(200, StatsResponse.of(service.stats(Requests.pathParameter(event, "code"))));
        } catch (UrlNotFoundException e) {
            return ApiResponses.error(404, e.getMessage());
        } catch (RuntimeException e) {
            return ApiResponses.serverError(context, e);
        }
    }
}
