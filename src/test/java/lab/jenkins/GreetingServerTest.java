package lab.jenkins;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GreetingServerTest {
    private static final HttpClient HTTP_CLIENT = HttpClient.newHttpClient();
    private static HttpServer server;

    @BeforeAll
    static void startServer() throws IOException {
        server = GreetingServer.create(0, "test-release");
        server.start();
    }

    @AfterAll
    static void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    @ParameterizedTest
    @DisplayName("The greeting accepts names and defaults for blank input")
    @CsvSource({"Alice, 'Hello, Alice!'", "'  Alice  ', 'Hello, Alice!'",
                "'', 'Hello, world!'", "'   ', 'Hello, world!'", "Мир, 'Hello, Мир!'"})
    void greetsWithNormalizedName(String name, String expected) {
        assertEquals(expected, GreetingServer.greeting(name));
    }

    @Test
    @DisplayName("Health endpoint identifies the running release")
    void reportsRunningRelease() throws IOException, InterruptedException {
        var response = request("GET", "/health");
        assertEquals(200, response.statusCode());
        assertEquals("status=UP release=test-release\n", response.body());
    }

    @Test
    @DisplayName("Greeting endpoint decodes the name in the URL")
    void greetsUsingPath() throws IOException, InterruptedException {
        var response = request("GET", "/greet/Ada%20Lovelace");
        assertEquals(200, response.statusCode());
        assertEquals("Hello, Ada Lovelace!\n", response.body());
    }

    @Test
    @DisplayName("Unknown routes return 404")
    void rejectsUnknownRoute() throws IOException, InterruptedException {
        assertEquals(404, request("GET", "/missing").statusCode());
    }

    @Test
    @DisplayName("Unsupported HTTP methods return 405 and advertise GET")
    void rejectsUnsupportedMethod() throws IOException, InterruptedException {
        var response = request("POST", "/health");
        assertEquals(405, response.statusCode());
        assertEquals("GET", response.headers().firstValue("Allow").orElseThrow());
    }

    private HttpResponse<String> request(String method, String path) throws IOException, InterruptedException {
        URI uri = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + path);
        HttpRequest request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(5))
                .method(method, HttpRequest.BodyPublishers.noBody()).build();
        return HTTP_CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
    }
}
