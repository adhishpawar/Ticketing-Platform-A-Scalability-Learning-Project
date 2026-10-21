package com.ticketing.support;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.Map;

import com.ticketing.TestcontainersConfiguration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Real HTTP against the running app (Tomcat, security, Hikari, PostgreSQL). All subclasses share
 * one Spring context and therefore one PostgreSQL container.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "app.admin.username=" + ApiIntegrationTest.ADMIN_USER,
                "app.admin.password=" + ApiIntegrationTest.ADMIN_PASSWORD,
                "management.server.port=0"
        })
@Import(TestcontainersConfiguration.class)
public abstract class ApiIntegrationTest {

    public static final String ADMIN_USER = "admin";
    public static final String ADMIN_PASSWORD = "test-admin-password";

    public record Response(int status, JsonNode body, Map<String, java.util.List<String>> headers) {
        public String header(String name) {
            return headers.entrySet().stream()
                    .filter(e -> e.getKey().equalsIgnoreCase(name))
                    .map(e -> e.getValue().getFirst())
                    .findFirst().orElse(null);
        }
    }

    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    @LocalServerPort
    protected int port;

    @Autowired
    protected JsonMapper json;

    @Autowired
    protected JdbcTemplate jdbc;

    protected void deleteAllData() {
        jdbc.execute("do $$ begin if to_regclass('booking') is not null then delete from booking; end if; end $$");
        jdbc.update("delete from event");
    }

    protected Response get(String path) {
        return send(request(path).GET());
    }

    protected Response post(String path, Object body) {
        return send(request(path).POST(bodyOf(body)).header("Content-Type", "application/json"));
    }

    protected Response adminPost(String path, Object body) {
        return send(asAdmin(request(path).POST(bodyOf(body)).header("Content-Type", "application/json")));
    }

    protected Response adminPut(String path, Object body) {
        return send(asAdmin(request(path).PUT(bodyOf(body)).header("Content-Type", "application/json")));
    }

    /** Creates an event through the admin API and returns its id. */
    protected long createEvent(String name, Instant startsAt, int capacity) {
        Response created = adminPost("/api/admin/events", eventJson(name, startsAt, capacity, "25.00"));
        if (created.status() != 201) {
            throw new IllegalStateException("event creation failed: " + created);
        }
        return created.body().get("id").asLong();
    }

    protected static Map<String, Object> eventJson(String name, Instant startsAt, int capacity, String price) {
        return Map.of(
                "name", name,
                "startsAt", startsAt.toString(),
                "capacity", capacity,
                "ticketPrice", Map.of("amount", price, "currency", "EUR"));
    }

    protected static Instant daysFromNow(int days) {
        return Instant.now().plus(days, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).timeout(Duration.ofSeconds(30));
    }

    private HttpRequest.Builder asAdmin(HttpRequest.Builder builder) {
        String token = Base64.getEncoder()
                .encodeToString((ADMIN_USER + ":" + ADMIN_PASSWORD).getBytes(StandardCharsets.UTF_8));
        return builder.header("Authorization", "Basic " + token);
    }

    private HttpRequest.BodyPublisher bodyOf(Object body) {
        String text = body instanceof String s ? s : json.writeValueAsString(body);
        return HttpRequest.BodyPublishers.ofString(text);
    }

    private Response send(HttpRequest.Builder builder) {
        try {
            HttpResponse<String> response = HTTP.send(builder.build(), HttpResponse.BodyHandlers.ofString());
            JsonNode body = response.body().isBlank() ? null : json.readTree(response.body());
            return new Response(response.statusCode(), body, response.headers().map());
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
