package lab.jenkins;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

public final class GreetingServer {
    private static final int PORT = 8080;

    private GreetingServer() {
    }

    public static void main(String[] args) throws IOException {
        String release = System.getenv().getOrDefault("APP_RELEASE", "local");
        HttpServer server = create(PORT, release);
        server.start();
    }

    static HttpServer create(int port, String release) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/", exchange -> handle(exchange, release));
        return server;
    }

    private static void handle(HttpExchange exchange, String release) throws IOException {
        try (exchange) {
            if (!"GET".equals(exchange.getRequestMethod())) {
                exchange.getResponseHeaders().set("Allow", "GET");
                respond(exchange, 405, "Method not allowed");
                return;
            }

            String path = exchange.getRequestURI().getPath();
            if ("/health".equals(path)) {
                respond(exchange, 200, "status=UP release=" + release);
            } else if ("/".equals(path) || "/greet".equals(path)) {
                respond(exchange, 200, greeting(""));
            } else if (path.startsWith("/greet/")) {
                respond(exchange, 200, greeting(path.substring("/greet/".length())));
            } else {
                respond(exchange, 404, "Not found");
            }
        }
    }

    static String greeting(String name) {
        String normalizedName = name.strip();
        return "Hello, " + (normalizedName.isEmpty() ? "world" : normalizedName) + "!";
    }

    private static void respond(HttpExchange exchange, int status, String message) throws IOException {
        byte[] body = (message + "\n").getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "text/plain; charset=utf-8");
        exchange.sendResponseHeaders(status, body.length);
        exchange.getResponseBody().write(body);
    }
}
