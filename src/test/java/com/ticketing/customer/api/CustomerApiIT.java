package com.ticketing.customer.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import com.ticketing.support.ApiIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CustomerApiIT extends ApiIntegrationTest {

    static final String PASSWORD = "a-long-enough-password";

    @BeforeEach
    void clean() {
        deleteAllData();
    }

    @Test
    void registeredCustomerCanSignInAndBook() {
        Response registered = post("/api/customers", Map.of("name", "Ada", "email", "Ada@Example.com", "password", PASSWORD));

        assertThat(registered.status()).isEqualTo(201);
        assertThat(registered.body().get("email").asString()).as("stored lower-case").isEqualTo("ada@example.com");
        assertThat(registered.body().has("password")).isFalse();
        assertThat(registered.body().has("passwordHash")).isFalse();

        long eventId = createEvent("Gig", daysFromNow(3), 10);
        Response booked = customerPost("ADA@example.com", PASSWORD, "/api/events/" + eventId + "/bookings",
                Map.of("tierId", tierIdOf(eventId), "quantity", 1));
        assertThat(booked.status()).as("email is case-insensitive at sign-in").isEqualTo(201);
        assertThat(booked.body().get("customerName").asString()).isEqualTo("Ada");
    }

    @Test
    void anEmailCanBeRegisteredOnlyOnce() {
        post("/api/customers", Map.of("name", "Ada", "email", "ada@example.com", "password", PASSWORD));

        Response again = post("/api/customers", Map.of("name", "Imposter", "email", "ADA@example.com", "password", PASSWORD));

        assertThat(again.status()).isEqualTo(409);
        assertThat(again.body().get("code").asString()).isEqualTo("EMAIL_TAKEN");
    }

    @Test
    void rejectsInvalidRegistrations() {
        Response response = post("/api/customers", Map.of("name", " ", "email", "not-an-email", "password", "short"));

        assertThat(response.status()).isEqualTo(400);
        assertThat(response.body().get("errors").findValuesAsString("field"))
                .containsExactlyInAnyOrder("name", "email", "password");
        assertThat(jdbc.queryForObject("select count(*) from customer", Integer.class)).isZero();
    }

    /** BCrypt accepts 72 bytes, not 72 characters: 40 two-byte characters must be a 400, not a 500. */
    @Test
    void rejectsAPasswordLongerThan72BytesEvenWhenItIsUnder72Characters() {
        String password = "é".repeat(40);   // 40 characters, 80 bytes in UTF-8

        Response response = post("/api/customers", Map.of("name", "Ada", "email", "ada@example.com", "password", password));

        assertThat(response.status()).isEqualTo(400);
        assertThat(jdbc.queryForObject("select count(*) from customer", Integer.class)).isZero();
    }

    @Test
    void aCustomerKnownFromEarlierBookingsCannotBeClaimedByRegistering() {
        // Migration V7 creates customers without a password from Stage 1–2 bookings.
        long existing = jdbc.queryForObject(
                "insert into customer (email, name, created_at) values ('old@example.com', 'Old name', now()) returning id",
                Long.class);
        long eventId = createEvent("Gig", daysFromNow(3), 10);
        assertThat(customerPost("old@example.com", PASSWORD, "/api/events/" + eventId + "/bookings",
                Map.of("tierId", tierIdOf(eventId), "quantity", 1)).status())
                .as("no password, so no sign-in").isEqualTo(401);

        Response registered = post("/api/customers",
                Map.of("name", "Someone else", "email", "OLD@example.com", "password", PASSWORD));

        assertThat(registered.status()).as("nothing proves they own that address").isEqualTo(409);
        assertThat(registered.body().get("code").asString()).isEqualTo("EMAIL_TAKEN");
        assertThat(jdbc.queryForObject("select password_hash from customer where id = ?", String.class, existing))
                .as("the account stays without a password").isNull();
        assertThat(jdbc.queryForObject("select name from customer where id = ?", String.class, existing))
                .as("and keeps its name").isEqualTo("Old name");
    }

    @Test
    void registrationIsPublic() {
        assertThat(post("/api/customers", Map.of("name", "Bob", "email", "bob@example.com", "password", PASSWORD)).status())
                .isEqualTo(201);
    }
}
