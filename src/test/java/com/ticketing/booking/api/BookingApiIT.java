package com.ticketing.booking.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import com.ticketing.support.ApiIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class BookingApiIT extends ApiIntegrationTest {

    @BeforeEach
    void clean() {
        deleteAllData();
    }

    @Test
    void customerBooksTicketsAndLooksUpTheBooking() {
        long eventId = createEvent("Jazz night", daysFromNow(7), 100);

        Response booked = customerPost("/api/events/" + eventId + "/bookings", bookingJson(tierIdOf(eventId), "Ada Lovelace", 3));

        assertThat(booked.status()).isEqualTo(201);
        String reference = booked.body().get("reference").asString();
        assertThat(reference).matches("[0-9A-HJKMNP-TV-Z]{10}");
        assertThat(booked.header("Location")).isEqualTo("/api/bookings/" + reference);
        assertThat(booked.body().get("quantity").asInt()).isEqualTo(3);
        assertThat(booked.body().get("unitPrice").get("amount").decimalValue()).isEqualByComparingTo("25.00");
        assertThat(booked.body().get("totalPrice").get("amount").decimalValue()).isEqualByComparingTo("75.00");

        Response lookup = lookUp("/api/bookings/" + reference);
        assertThat(lookup.status()).isEqualTo(200);
        assertThat(lookup.body().get("customerName").asString()).as("name comes from the account").isEqualTo(CUSTOMER_NAME);
        assertThat(lookup.body().get("customerEmail").asString()).isEqualTo(CUSTOMER_EMAIL);
        assertThat(lookup.body().get("event").get("id").asLong()).isEqualTo(eventId);
        assertThat(lookup.body().get("event").get("name").asString()).isEqualTo("Jazz night");
        assertThat(lookup.body().get("tier").get("id").asLong()).isEqualTo(tierIdOf(eventId));
        assertThat(lookup.body().get("tier").get("name").asString()).isEqualTo("General admission");

        assertThat(get("/api/events/" + eventId).body().get("ticketsAvailable").asInt()).isEqualTo(97);
    }

    @Test
    void bookingKeepsThePriceAtTheTimeOfBooking() {
        long eventId = createEvent("Gig", daysFromNow(7), 100);
        String reference = customerPost("/api/events/" + eventId + "/bookings", bookingJson(tierIdOf(eventId), "Ada", 2))
                .body().get("reference").asString();

        adminPut("/api/admin/events/" + eventId, eventJson("Gig", daysFromNow(7),
                List.of(tierJson(tierIdOf(eventId), "General admission", "99.00", 100))));

        assertThat(lookUp("/api/bookings/" + reference).body().get("totalPrice").get("amount").decimalValue())
                .isEqualByComparingTo("50.00");
    }

    @Test
    void cannotBookMoreThanAvailable() {
        long eventId = createEvent("Small room", daysFromNow(3), 4);
        customerPost("/api/events/" + eventId + "/bookings", bookingJson(tierIdOf(eventId), "Ada", 3));

        Response response = customerPost("/api/events/" + eventId + "/bookings", bookingJson(tierIdOf(eventId), "Bob", 2));

        assertThat(response.status()).isEqualTo(409);
        assertThat(response.body().get("code").asString()).isEqualTo("TICKETS_UNAVAILABLE");
        assertThat(response.body().get("ticketsAvailable").asInt()).isEqualTo(1);
        assertThat(ticketsBooked(eventId)).isEqualTo(3);
        assertThat(bookingCount(eventId)).isEqualTo(1);
    }

    @Test
    void cannotBookAStartedEvent() {
        long eventId = createEvent("Gig", daysFromNow(3), 10);
        jdbc.update("update event set starts_at = now() - interval '1 minute' where id = ?", eventId);

        Response response = customerPost("/api/events/" + eventId + "/bookings", bookingJson(tierIdOf(eventId), "Ada", 1));

        assertThat(response.status()).isEqualTo(409);
        assertThat(response.body().get("code").asString()).isEqualTo("BOOKING_CLOSED");
        assertThat(bookingCount(eventId)).isZero();
    }

    @Test
    void bookingUnknownEventIs404() {
        Response response = customerPost("/api/events/987654/bookings", bookingJson(1L, "Ada", 1));

        assertThat(response.status()).isEqualTo(404);
        assertThat(response.body().get("code").asString()).isEqualTo("EVENT_NOT_FOUND");
    }

    @Test
    void rejectsInvalidBookingRequests() {
        long eventId = createEvent("Gig", daysFromNow(3), 100);

        Response response = customerPost("/api/events/" + eventId + "/bookings",
                Map.of("tierId", tierIdOf(eventId), "quantity", 11));

        assertThat(response.status()).isEqualTo(400);
        assertThat(response.body().get("code").asString()).isEqualTo("VALIDATION_FAILED");
        assertThat(response.body().get("errors").findValuesAsString("field"))
                .containsExactly("quantity");
        assertThat(customerPost("/api/events/" + eventId + "/bookings", bookingJson(tierIdOf(eventId), "Ada", 0)).status()).isEqualTo(400);
        assertThat(ticketsBooked(eventId)).isZero();
    }

    @Test
    void identicalSubmissionsCreateSeparateBookings() {
        // Documented Stage 1 behaviour (plan §6.3): no deduplication of repeated submissions.
        long eventId = createEvent("Gig", daysFromNow(3), 100);

        Response first = customerPost("/api/events/" + eventId + "/bookings", bookingJson(tierIdOf(eventId), "Ada", 2));
        Response second = customerPost("/api/events/" + eventId + "/bookings", bookingJson(tierIdOf(eventId), "Ada", 2));

        assertThat(first.status()).isEqualTo(201);
        assertThat(second.status()).isEqualTo(201);
        assertThat(second.body().get("reference").asString()).isNotEqualTo(first.body().get("reference").asString());
        assertThat(ticketsBooked(eventId)).isEqualTo(4);
    }

    @Test
    void aBookingIsVisibleOnlyToTheCustomerWhoMadeIt() {
        long eventId = createEvent("Gig", daysFromNow(3), 10);
        String reference = customerPost("/api/events/" + eventId + "/bookings", bookingJson(tierIdOf(eventId), "Ada", 1))
                .body().get("reference").asString();
        registerCustomer("Someone Else", "someone-else@example.com", "another-long-password");

        assertThat(get("/api/bookings/" + reference).status()).as("anonymous").isEqualTo(401);
        Response other = customerGet("someone-else@example.com", "another-long-password", "/api/bookings/" + reference);
        assertThat(other.status()).as("another customer cannot tell it exists").isEqualTo(404);
        assertThat(other.body().get("code").asString()).isEqualTo("BOOKING_NOT_FOUND");
        assertThat(lookUp("/api/bookings/" + reference).status()).as("the owner").isEqualTo(200);
    }

    /** GET as the default customer. */
    private Response lookUp(String path) {
        return customerGet(CUSTOMER_EMAIL, CUSTOMER_PASSWORD, path);
    }

    @Test
    void unknownAndMalformedReferencesAreBoth404() {
        defaultCustomerId();
        assertThat(lookUp("/api/bookings/ABCDEFGH01").status()).isEqualTo(404);
        Response malformed = lookUp("/api/bookings/nope");
        assertThat(malformed.status()).isEqualTo(404);
        assertThat(malformed.body().get("code").asString()).isEqualTo("BOOKING_NOT_FOUND");
    }

    @Test
    void tiersAreBookedAndSoldOutIndependently() {
        long eventId = createEvent("Two tiers", daysFromNow(5), 1);
        long standing = tierIdOf(eventId);
        adminPut("/api/admin/events/" + eventId, eventJson("Two tiers", daysFromNow(5), List.of(
                tierJson(standing, "Standing", "20", 1), tierJson(null, "VIP", "80", 3))));
        long vip = jdbc.queryForObject("select id from price_tier where event_id = ? and name = 'VIP'", Long.class, eventId);

        assertThat(customerPost("/api/events/" + eventId + "/bookings", bookingJson(standing, "Ada", 1)).status()).isEqualTo(201);
        Response soldOut = customerPost("/api/events/" + eventId + "/bookings", bookingJson(standing, "Bob", 1));
        Response vipBooked = customerPost("/api/events/" + eventId + "/bookings", bookingJson(vip, "Cy", 2));

        assertThat(soldOut.status()).isEqualTo(409);
        assertThat(soldOut.body().get("code").asString()).isEqualTo("TICKETS_UNAVAILABLE");
        assertThat(soldOut.body().get("ticketsAvailable").asInt()).isZero();
        assertThat(vipBooked.status()).isEqualTo(201);
        assertThat(vipBooked.body().get("unitPrice").get("amount").decimalValue()).isEqualByComparingTo("80.00");
        assertThat(vipBooked.body().get("totalPrice").get("amount").decimalValue()).isEqualByComparingTo("160.00");
        assertThat(vipBooked.body().get("tier").get("name").asString()).isEqualTo("VIP");
        assertThat(get("/api/events/" + eventId).body().get("ticketsAvailable").asInt()).isEqualTo(1);
    }

    @Test
    void aTierOfAnotherEventIsNotFound() {
        long eventId = createEvent("Gig", daysFromNow(3), 10);
        long otherEvent = createEvent("Other", daysFromNow(3), 10);

        Response response = customerPost("/api/events/" + eventId + "/bookings", bookingJson(tierIdOf(otherEvent), "Ada", 1));

        assertThat(response.status()).isEqualTo(404);
        assertThat(response.body().get("code").asString()).isEqualTo("TIER_NOT_FOUND");
        assertThat(ticketsBooked(otherEvent)).isZero();
    }

    @Test
    void tierIdIsRequired() {
        long eventId = createEvent("Gig", daysFromNow(3), 10);

        Response response = customerPost("/api/events/" + eventId + "/bookings",
                Map.of("quantity", 1));

        assertThat(response.status()).isEqualTo(400);
        assertThat(response.body().get("errors").findValuesAsString("field")).containsExactly("tierId");
    }

    @Test
    void bookingRequiresASignedInCustomer() {
        long eventId = createEvent("Gig", daysFromNow(3), 10);

        Response anonymous = post("/api/events/" + eventId + "/bookings", bookingJson(tierIdOf(eventId), "Ada", 1));
        Response wrongPassword = customerPost(CUSTOMER_EMAIL, "not-the-password", "/api/events/" + eventId + "/bookings",
                bookingJson(tierIdOf(eventId), "Ada", 1));

        assertThat(anonymous.status()).isEqualTo(401);
        assertThat(wrongPassword.status()).isEqualTo(401);
        assertThat(ticketsBooked(eventId)).isZero();
    }

    @Test
    void theAdminCannotBookAsACustomer() {
        long eventId = createEvent("Gig", daysFromNow(3), 10);

        Response response = customerPost(ADMIN_USER, ADMIN_PASSWORD, "/api/events/" + eventId + "/bookings",
                bookingJson(tierIdOf(eventId), "Admin", 1));

        assertThat(response.status()).isEqualTo(403);
    }

    @Test
    void theBookingBelongsToTheSignedInCustomer() {
        long eventId = createEvent("Gig", daysFromNow(3), 10);

        String reference = customerPost("/api/events/" + eventId + "/bookings", bookingJson(tierIdOf(eventId), "Ada", 1))
                .body().get("reference").asString();

        assertThat(jdbc.queryForObject("select customer_id from booking where reference = ?", Long.class, reference))
                .isEqualTo(defaultCustomerId());
    }

    private int ticketsBooked(long eventId) {
        return jdbc.queryForObject("select coalesce(sum(tickets_booked), 0) from price_tier where event_id = ?",
                Integer.class, eventId);
    }

    private int bookingCount(long eventId) {
        return jdbc.queryForObject("select count(*) from booking where event_id = ?", Integer.class, eventId);
    }

    static Map<String, Object> bookingJson(long tierId, String name, int quantity) {
        // {@code name} only labels the attempt in the test: since Stage 3 the name comes from the account.
        return Map.of("tierId", tierId, "quantity", quantity);
    }
}
