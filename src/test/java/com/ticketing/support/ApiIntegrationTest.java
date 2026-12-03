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
import java.util.HashMap;
import java.util.List;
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

    public record Response(int status, JsonNode body, Map<String, List<String>> headers) {
        public String header(String name) {
            return headers.entrySet().stream()
                    .filter(e -> e.getKey().equalsIgnoreCase(name))
                    .map(e -> e.getValue().getFirst())
                    .findFirst().orElse(null);
        }
    }

    private static final HttpClient HTTP = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).connectTimeout(Duration.ofSeconds(5)).build();

    @LocalServerPort
    protected int port;

    @Autowired
    protected JsonMapper json;

    @Autowired
    protected JdbcTemplate jdbc;

    protected void deleteAllData() {
        jdbc.update("delete from booking");
        jdbc.update("delete from event_performer");
        jdbc.update("delete from price_tier");
        jdbc.update("delete from event");
        jdbc.update("delete from performer");
        jdbc.update("delete from venue");
        jdbc.update("delete from category");
        jdbc.update("delete from customer");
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

    /** The customer every booking test signs in as, registered on first use after a cleanup. */
    public static final String CUSTOMER_EMAIL = "test-customer@example.com";
    public static final String CUSTOMER_NAME = "Test Customer";
    public static final String CUSTOMER_PASSWORD = "correct-horse-battery";

    protected long registerCustomer(String name, String email, String password) {
        Response created = post("/api/customers", Map.of("name", name, "email", email, "password", password));
        if (created.status() != 201) {
            throw new IllegalStateException("customer registration failed: " + created);
        }
        return created.body().get("id").asLong();
    }

    protected long defaultCustomerId() {
        List<Long> ids = jdbc.queryForList("select id from customer where email = ?", Long.class, CUSTOMER_EMAIL);
        return ids.isEmpty() ? registerCustomer(CUSTOMER_NAME, CUSTOMER_EMAIL, CUSTOMER_PASSWORD) : ids.getFirst();
    }

    /** POST as the default customer (registered if needed). */
    protected Response customerPost(String path, Object body) {
        defaultCustomerId();
        return customerPost(CUSTOMER_EMAIL, CUSTOMER_PASSWORD, path, body);
    }

    protected Response customerPost(String email, String password, String path, Object body) {
        return send(withBasic(request(path).POST(bodyOf(body)).header("Content-Type", "application/json"), email, password));
    }

    protected Response customerGet(String email, String password, String path) {
        return send(withBasic(request(path).GET(), email, password));
    }

    protected Response adminPut(String path, Object body) {
        return send(asAdmin(request(path).PUT(bodyOf(body)).header("Content-Type", "application/json")));
    }

    /** Creates a venue through the admin API and returns its id. */
    protected long createVenue(String name, String city) {
        Response created = adminPost("/api/admin/venues", Map.of("name", name, "city", city));
        if (created.status() != 201) {
            throw new IllegalStateException("venue creation failed: " + created);
        }
        return created.body().get("id").asLong();
    }

    /** Creates a performer through the admin API and returns its id. */
    protected long createPerformer(String name) {
        Response created = adminPost("/api/admin/performers", Map.of("name", name));
        if (created.status() != 201) {
            throw new IllegalStateException("performer creation failed: " + created);
        }
        return created.body().get("id").asLong();
    }

    /** The venue and performer used by the one-tier helpers below; created on first use after a cleanup. */
    protected long defaultVenueId() {
        List<Long> ids = jdbc.queryForList("select id from venue order by id limit 1", Long.class);
        return ids.isEmpty() ? createVenue("Test hall", "Testville") : ids.getFirst();
    }

    protected long defaultCategoryId() {
        List<Long> ids = jdbc.queryForList("select id from category order by id limit 1", Long.class);
        return ids.isEmpty() ? createCategory("Concerts") : ids.getFirst();
    }

    protected long createCategory(String name) {
        Response created = adminPost("/api/admin/categories", Map.of("name", name));
        if (created.status() != 201) {
            throw new IllegalStateException("category creation failed: " + created);
        }
        return created.body().get("id").asLong();
    }

    protected long defaultPerformerId() {
        List<Long> ids = jdbc.queryForList("select id from performer order by id limit 1", Long.class);
        return ids.isEmpty() ? createPerformer("Test band") : ids.getFirst();
    }

    /** Creates an event with one "General admission" tier at 25.00 EUR and returns the event id. */
    protected long createEvent(String name, Instant startsAt, int capacity) {
        Response created = adminPost("/api/admin/events", eventJson(name, startsAt, capacity, "25.00"));
        if (created.status() != 201) {
            throw new IllegalStateException("event creation failed: " + created);
        }
        return created.body().get("id").asLong();
    }

    /** The id of the (only) tier of an event made with {@link #createEvent}. */
    protected long tierIdOf(long eventId) {
        return jdbc.queryForObject("select id from price_tier where event_id = ? order by sort_order limit 1",
                Long.class, eventId);
    }

    protected Map<String, Object> eventJson(String name, Instant startsAt, int capacity, String price) {
        return eventJson(name, startsAt, List.of(tierJson(null, "General admission", price, capacity)));
    }

    protected Map<String, Object> eventJson(String name, Instant startsAt, List<Map<String, Object>> tiers) {
        return Map.of(
                "name", name,
                "startsAt", startsAt.toString(),
                "venueId", defaultVenueId(),
                "categoryId", defaultCategoryId(),
                "performerIds", List.of(defaultPerformerId()),
                "tiers", tiers);
    }

    protected static Map<String, Object> tierJson(Long id, String name, String price, int capacity) {
        Map<String, Object> tier = new HashMap<>();
        if (id != null) {
            tier.put("id", id);
        }
        tier.put("name", name);
        tier.put("price", Map.of("amount", price, "currency", "EUR"));
        tier.put("capacity", capacity);
        return tier;
    }

    protected static Instant daysFromNow(int days) {
        return Instant.now().plus(days, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).timeout(Duration.ofSeconds(30));
    }

    private HttpRequest.Builder asAdmin(HttpRequest.Builder builder) {
        return withBasic(builder, ADMIN_USER, ADMIN_PASSWORD);
    }

    private static HttpRequest.Builder withBasic(HttpRequest.Builder builder, String username, String password) {
        String token = Base64.getEncoder()
                .encodeToString((username + ":" + password).getBytes(StandardCharsets.UTF_8));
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
