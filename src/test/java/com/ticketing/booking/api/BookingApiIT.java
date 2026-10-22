package com.ticketing.booking.api;

import static org.assertj.core.api.Assertions.assertThat;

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

        Response booked = post("/api/events/" + eventId + "/bookings", bookingJson("Ada Lovelace", 3));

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

        assertThat(get("/api/events/" + eventId).body().get("ticketsAvailable").asInt()).isEqualTo(97);
    }

    @Test
    void bookingKeepsThePriceAtTheTimeOfBooking() {
        long eventId = createEvent("Gig", daysFromNow(7), 100);
        String reference = post("/api/events/" + eventId + "/bookings", bookingJson("Ada", 2))
                .body().get("reference").asString();

        adminPut("/api/admin/events/" + eventId, eventJson("Gig", daysFromNow(7), 100, "99.00"));

        assertThat(get("/api/bookings/" + reference).body().get("totalPrice").get("amount").decimalValue())
                .isEqualByComparingTo("50.00");
    }

    @Test
    void cannotBookMoreThanAvailable() {
        long eventId = createEvent("Small room", daysFromNow(3), 4);
        post("/api/events/" + eventId + "/bookings", bookingJson("Ada", 3));

        Response response = post("/api/events/" + eventId + "/bookings", bookingJson("Bob", 2));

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

        Response response = post("/api/events/" + eventId + "/bookings", bookingJson("Ada", 1));

        assertThat(response.status()).isEqualTo(409);
        assertThat(response.body().get("code").asString()).isEqualTo("BOOKING_CLOSED");
        assertThat(bookingCount(eventId)).isZero();
    }

    @Test
    void bookingUnknownEventIs404() {
        Response response = post("/api/events/987654/bookings", bookingJson("Ada", 1));

        assertThat(response.status()).isEqualTo(404);
        assertThat(response.body().get("code").asString()).isEqualTo("EVENT_NOT_FOUND");
    }

    @Test
    void rejectsInvalidBookingRequests() {
        long eventId = createEvent("Gig", daysFromNow(3), 100);

        Response response = post("/api/events/" + eventId + "/bookings",
                Map.of("customerName", "", "customerEmail", "not-an-email", "quantity", 11));

        assertThat(response.status()).isEqualTo(400);
        assertThat(response.body().get("code").asString()).isEqualTo("VALIDATION_FAILED");
        assertThat(response.body().get("errors").findValuesAsString("field"))
                .containsExactlyInAnyOrder("customerName", "customerEmail", "quantity");
        assertThat(post("/api/events/" + eventId + "/bookings", bookingJson("Ada", 0)).status()).isEqualTo(400);
        assertThat(ticketsBooked(eventId)).isZero();
    }

    @Test
    void identicalSubmissionsCreateSeparateBookings() {
        // Documented Stage 1 behaviour (plan §6.3): no deduplication of repeated submissions.
        long eventId = createEvent("Gig", daysFromNow(3), 100);

        Response first = post("/api/events/" + eventId + "/bookings", bookingJson("Ada", 2));
        Response second = post("/api/events/" + eventId + "/bookings", bookingJson("Ada", 2));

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

    private int ticketsBooked(long eventId) {
        return jdbc.queryForObject("select tickets_booked from event where id = ?", Integer.class, eventId);
    }

    private int bookingCount(long eventId) {
        return jdbc.queryForObject("select count(*) from booking where event_id = ?", Integer.class, eventId);
    }

    static Map<String, Object> bookingJson(String name, int quantity) {
        return Map.of("customerName", name, "customerEmail", "customer@example.com", "quantity", quantity);
    }
}
