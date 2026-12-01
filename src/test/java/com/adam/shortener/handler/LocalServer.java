package com.adam.shortener.handler;

import com.adam.shortener.repo.DynamoUrlRepository;
import com.adam.shortener.repo.LocalDynamoDb;
import com.adam.shortener.service.UrlService;
import com.amazonaws.services.lambda.runtime.events.APIGatewayV2HTTPEvent;
import com.amazonaws.services.lambda.runtime.events.APIGatewayV2HTTPResponse;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class LocalServer implements AutoCloseable {

    private static final String STATS_PREFIX = "/stats/";

    private final LocalDynamoDb dynamoDb;
    private final HttpServer server;
    private final ExecutorService executor;
    private final ShortenHandler shorten;
    private final RedirectHandler redirect;
    private final StatsHandler stats;
    private final HomeHandler home;

    private LocalServer(int port) throws IOException {
        this.dynamoDb = LocalDynamoDb.start();
        dynamoDb.recreateTable();
        UrlService service = new UrlService(new DynamoUrlRepository(dynamoDb.client(), LocalDynamoDb.TABLE_NAME));
        this.shorten = new ShortenHandler(service);
        this.redirect = new RedirectHandler(service);
        this.stats = new StatsHandler(service);
        this.home = new HomeHandler();
        this.executor = Executors.newVirtualThreadPerTaskExecutor();
        this.server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), port), 0);
        server.createContext("/", this::handle);
        server.setExecutor(executor);
        server.start();
    }

    public static LocalServer start(int port) throws IOException {
        return new LocalServer(port);
    }

    public int port() {
        return server.getAddress().getPort();
    }

    public static void main(String[] args) throws IOException {
        int port = args.length > 0 ? Integer.parseInt(args[0]) : 8080;
        LocalServer localServer = start(port);
        String base = "http://localhost:" + localServer.port();
        System.out.println();
        System.out.println("URL shortener running at " + base + "  (Ctrl+C to stop, data resets on restart)");
        System.out.println();
        System.out.println("  Open " + base + " in your browser, or use curl:");
        System.out.println();
        System.out.println("  curl -i -X POST " + base + "/shorten -H \"Content-Type: application/json\" -d \"{\\\"url\\\":\\\"https://example.com\\\"}\"");
        System.out.println("  curl -i " + base + "/<code>");
        System.out.println("  curl -i " + base + "/stats/<code>");
        System.out.println();
        Runtime.getRuntime().addShutdownHook(new Thread(localServer::close));
    }

    @Override
    public void close() {
        server.stop(0);
        executor.shutdownNow();
        dynamoDb.close();
    }

    private void handle(HttpExchange exchange) throws IOException {
        try (exchange) {
            write(exchange, route(exchange));
        }
    }

    private APIGatewayV2HTTPResponse route(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod().toUpperCase(Locale.ROOT);
        String path = exchange.getRequestURI().getPath();
        APIGatewayV2HTTPEvent event = toEvent(exchange);

        if (path.equals("/shorten")) {
            return method.equals("POST")
                    ? shorten.handleRequest(event, null)
                    : ApiResponses.error(405, "Method not allowed");
        }
        if (!method.equals("GET")) {
            return ApiResponses.error(405, "Method not allowed");
        }
        if (path.equals("/")) {
            return home.handleRequest(event, null);
        }
        if (path.startsWith(STATS_PREFIX)) {
            event.setPathParameters(Map.of("code", path.substring(STATS_PREFIX.length())));
            return stats.handleRequest(event, null);
        }
        event.setPathParameters(Map.of("code", path.substring(1)));
        return redirect.handleRequest(event, null);
    }

    private static APIGatewayV2HTTPEvent toEvent(HttpExchange exchange) throws IOException {
        Map<String, String> headers = new HashMap<>();
        for (Map.Entry<String, List<String>> header : exchange.getRequestHeaders().entrySet()) {
            if (!header.getValue().isEmpty()) {
                headers.put(header.getKey().toLowerCase(Locale.ROOT), header.getValue().get(0));
            }
        }
        headers.putIfAbsent("x-forwarded-proto", "http");
        byte[] bytes = exchange.getRequestBody().readAllBytes();

        APIGatewayV2HTTPEvent event = new APIGatewayV2HTTPEvent();
        event.setHeaders(headers);
        event.setBody(new String(bytes, StandardCharsets.UTF_8));
        return event;
    }

    private static void write(HttpExchange exchange, APIGatewayV2HTTPResponse response) throws IOException {
        if (response.getHeaders() != null) {
            response.getHeaders().forEach((name, value) -> exchange.getResponseHeaders().set(name, value));
        }
        String body = response.getBody();
        byte[] bytes = body == null ? new byte[0] : body.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(response.getStatusCode(), bytes.length == 0 ? -1 : bytes.length);
        if (bytes.length > 0) {
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        }
    }
}
