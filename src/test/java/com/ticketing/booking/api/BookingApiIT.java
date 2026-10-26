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

        Response booked = post("/api/events/" + eventId + "/bookings", bookingJson(tierIdOf(eventId), "Ada Lovelace", 3));

        assertThat(booked.status()).isEqualTo(201);
        String reference = booked.body().get("reference").asString();
        assertThat(reference).matches("[0-9A-HJKMNP-TV-Z]{10}");
        assertThat(booked.header("Location")).isEqualTo("/api/bookings/" + reference);
        assertThat(booked.body().get("quantity").asInt()).isEqualTo(3);
        assertThat(booked.body().get("unitPrice").get("amount").decimalValue()).isEqualByComparingTo("25.00");
        assertThat(booked.body().get("totalPrice").get("amount").decimalValue()).isEqualByComparingTo("75.00");

        Response lookup = get("/api/bookings/" + reference);
        assertThat(lookup.status()).isEqualTo(200);
        assertThat(lookup.body().get("customerName").asString()).isEqualTo("Ada Lovelace");
        assertThat(lookup.body().get("event").get("id").asLong()).isEqualTo(eventId);
        assertThat(lookup.body().get("event").get("name").asString()).isEqualTo("Jazz night");
        assertThat(lookup.body().get("tier").get("id").asLong()).isEqualTo(tierIdOf(eventId));
        assertThat(lookup.body().get("tier").get("name").asString()).isEqualTo("General admission");

        assertThat(get("/api/events/" + eventId).body().get("ticketsAvailable").asInt()).isEqualTo(97);
    }

    @Test
    void bookingKeepsThePriceAtTheTimeOfBooking() {
        long eventId = createEvent("Gig", daysFromNow(7), 100);
        String reference = post("/api/events/" + eventId + "/bookings", bookingJson(tierIdOf(eventId), "Ada", 2))
                .body().get("reference").asString();

        adminPut("/api/admin/events/" + eventId, eventJson("Gig", daysFromNow(7),
                List.of(tierJson(tierIdOf(eventId), "General admission", "99.00", 100))));

        assertThat(get("/api/bookings/" + reference).body().get("totalPrice").get("amount").decimalValue())
                .isEqualByComparingTo("50.00");
    }

    @Test
    void cannotBookMoreThanAvailable() {
        long eventId = createEvent("Small room", daysFromNow(3), 4);
        post("/api/events/" + eventId + "/bookings", bookingJson(tierIdOf(eventId), "Ada", 3));

        Response response = post("/api/events/" + eventId + "/bookings", bookingJson(tierIdOf(eventId), "Bob", 2));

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

        Response response = post("/api/events/" + eventId + "/bookings", bookingJson(tierIdOf(eventId), "Ada", 1));

        assertThat(response.status()).isEqualTo(409);
        assertThat(response.body().get("code").asString()).isEqualTo("BOOKING_CLOSED");
        assertThat(bookingCount(eventId)).isZero();
    }

    @Test
    void bookingUnknownEventIs404() {
        Response response = post("/api/events/987654/bookings", bookingJson(1L, "Ada", 1));

        assertThat(response.status()).isEqualTo(404);
        assertThat(response.body().get("code").asString()).isEqualTo("EVENT_NOT_FOUND");
    }

    @Test
    void rejectsInvalidBookingRequests() {
        long eventId = createEvent("Gig", daysFromNow(3), 100);

        Response response = post("/api/events/" + eventId + "/bookings",
                Map.of("tierId", tierIdOf(eventId), "customerName", "", "customerEmail", "not-an-email", "quantity", 11));

        assertThat(response.status()).isEqualTo(400);
        assertThat(response.body().get("code").asString()).isEqualTo("VALIDATION_FAILED");
        assertThat(response.body().get("errors").findValuesAsString("field"))
                .containsExactlyInAnyOrder("customerName", "customerEmail", "quantity");
        assertThat(post("/api/events/" + eventId + "/bookings", bookingJson(tierIdOf(eventId), "Ada", 0)).status()).isEqualTo(400);
        assertThat(ticketsBooked(eventId)).isZero();
    }

    @Test
    void identicalSubmissionsCreateSeparateBookings() {
        // Documented Stage 1 behaviour (plan §6.3): no deduplication of repeated submissions.
        long eventId = createEvent("Gig", daysFromNow(3), 100);

        Response first = post("/api/events/" + eventId + "/bookings", bookingJson(tierIdOf(eventId), "Ada", 2));
        Response second = post("/api/events/" + eventId + "/bookings", bookingJson(tierIdOf(eventId), "Ada", 2));

        assertThat(first.status()).isEqualTo(201);
        assertThat(second.status()).isEqualTo(201);
        assertThat(second.body().get("reference").asString()).isNotEqualTo(first.body().get("reference").asString());
        assertThat(ticketsBooked(eventId)).isEqualTo(4);
    }

    @Test
    void unknownAndMalformedReferencesAreBoth404() {
        assertThat(get("/api/bookings/ABCDEFGH01").status()).isEqualTo(404);
        Response malformed = get("/api/bookings/nope");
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

        assertThat(post("/api/events/" + eventId + "/bookings", bookingJson(standing, "Ada", 1)).status()).isEqualTo(201);
        Response soldOut = post("/api/events/" + eventId + "/bookings", bookingJson(standing, "Bob", 1));
        Response vipBooked = post("/api/events/" + eventId + "/bookings", bookingJson(vip, "Cy", 2));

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

        Response response = post("/api/events/" + eventId + "/bookings", bookingJson(tierIdOf(otherEvent), "Ada", 1));

        assertThat(response.status()).isEqualTo(404);
        assertThat(response.body().get("code").asString()).isEqualTo("TIER_NOT_FOUND");
        assertThat(ticketsBooked(otherEvent)).isZero();
    }

    @Test
    void tierIdIsRequired() {
        long eventId = createEvent("Gig", daysFromNow(3), 10);

        Response response = post("/api/events/" + eventId + "/bookings",
                Map.of("customerName", "Ada", "customerEmail", "ada@example.com", "quantity", 1));

        assertThat(response.status()).isEqualTo(400);
        assertThat(response.body().get("errors").findValuesAsString("field")).containsExactly("tierId");
    }

    private int ticketsBooked(long eventId) {
        return jdbc.queryForObject("select coalesce(sum(tickets_booked), 0) from price_tier where event_id = ?",
                Integer.class, eventId);
    }

    private int bookingCount(long eventId) {
        return jdbc.queryForObject("select count(*) from booking where event_id = ?", Integer.class, eventId);
    }

    static Map<String, Object> bookingJson(long tierId, String name, int quantity) {
        return Map.of("tierId", tierId, "customerName", name, "customerEmail", "customer@example.com",
                "quantity", quantity);
    }
}
