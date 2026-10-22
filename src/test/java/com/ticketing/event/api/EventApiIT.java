package com.ticketing.event.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.Map;

import com.ticketing.support.ApiIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class EventApiIT extends ApiIntegrationTest {

    @BeforeEach
    void clean() {
        deleteAllData();
    }

    @Test
    void adminCreatesEventAndPublicCanReadIt() {
        Response created = adminPost("/api/admin/events", eventJson("Jazz night", daysFromNow(7), 300, "25.5"));

        assertThat(created.status()).isEqualTo(201);
        long id = created.body().get("id").asLong();
        assertThat(created.header("Location")).isEqualTo("/api/events/" + id);

        Response detail = get("/api/events/" + id);
        assertThat(detail.status()).isEqualTo(200);
        assertThat(detail.body().get("name").asString()).isEqualTo("Jazz night");
        assertThat(detail.body().get("capacity").asInt()).isEqualTo(300);
        assertThat(detail.body().get("ticketsAvailable").asInt()).isEqualTo(300);
        assertThat(detail.body().get("bookable").asBoolean()).isTrue();
        assertThat(detail.body().get("ticketPrice").get("amount").decimalValue()).isEqualByComparingTo("25.50");
        assertThat(detail.body().get("ticketPrice").get("currency").asString()).isEqualTo("EUR");
        assertThat(detail.body().get("startsAt").asString()).endsWith("Z");
    }

    @Test
    void adminEndpointsRequireCredentials() {
        Response response = post("/api/admin/events", eventJson("x", daysFromNow(1), 10, "1.00"));

        assertThat(response.status()).isEqualTo(401);
    }

    @Test
    void createRejectsInvalidInputWithFieldErrors() {
        Map<String, Object> body = new HashMap<>(eventJson(" ", daysFromNow(-1), 0, "-1"));
        body.put("ticketPrice", Map.of("amount", "10.123", "currency", "XYZ"));

        Response response = adminPost("/api/admin/events", body);

        assertThat(response.status()).isEqualTo(400);
        assertThat(response.header("Content-Type")).startsWith("application/problem+json");
        assertThat(response.body().get("code").asString()).isEqualTo("VALIDATION_FAILED");
        assertThat(response.body().get("errors").findValuesAsString("field"))
                .contains("name", "startsAt", "capacity", "ticketPrice.amount", "ticketPrice.currencyValid");
    }

    @Test
    void createRejectsMalformedJson() {
        Response response = adminPost("/api/admin/events", "{not json");

        assertThat(response.status()).isEqualTo(400);
        assertThat(response.body().get("code").asString()).isEqualTo("BAD_REQUEST");
    }

    @Test
    void unknownEventIs404() {
        Response response = get("/api/events/999999");

        assertThat(response.status()).isEqualTo(404);
        assertThat(response.body().get("code").asString()).isEqualTo("EVENT_NOT_FOUND");
    }

    @Test
    void nonNumericEventIdIs400() {
        assertThat(get("/api/events/abc").status()).isEqualTo(400);
    }

    @Test
    void listsOnlyUpcomingEventsSoonestFirstWithPaging() {
        long later = createEvent("later", daysFromNow(10), 100);
        long sooner = createEvent("sooner", daysFromNow(2), 100);
        long middle = createEvent("middle", daysFromNow(5), 100);
        long past = createEvent("past", daysFromNow(3), 100);
        jdbc.update("update event set starts_at = now() - interval '1 day' where id = ?", past);

        Response firstPage = get("/api/events?page=0&size=2");

        assertThat(firstPage.status()).isEqualTo(200);
        assertThat(firstPage.body().get("content").findValuesAsString("name")).containsExactly("sooner", "middle");
        assertThat(firstPage.body().get("page").get("totalElements").asInt()).isEqualTo(3);
        assertThat(firstPage.body().get("page").get("totalPages").asInt()).isEqualTo(2);
        assertThat(get("/api/events?page=1&size=2").body().get("content").findValuesAsString("name"))
                .containsExactly("later");
        assertThat(sooner).isNotEqualTo(later).isNotEqualTo(middle);
    }

    @Test
    void listRejectsOutOfRangePaging() {
        Response response = get("/api/events?size=101");

        assertThat(response.status()).isEqualTo(400);
        assertThat(response.body().get("code").asString()).isEqualTo("VALIDATION_FAILED");
        assertThat(get("/api/events?page=-1").status()).isEqualTo(400);
    }

    @Test
    void adminUpdatesEvent() {
        long id = createEvent("Gig", daysFromNow(4), 100);

        Response updated = adminPut("/api/admin/events/" + id, eventJson("Gig (late show)", daysFromNow(5), 120, "30"));

        assertThat(updated.status()).isEqualTo(200);
        assertThat(updated.body().get("name").asString()).isEqualTo("Gig (late show)");
        assertThat(updated.body().get("capacity").asInt()).isEqualTo(120);
    }

    @Test
    void updateCannotReduceCapacityBelowTicketsBooked() {
        long id = createEvent("Gig", daysFromNow(4), 100);
        jdbc.update("update event set tickets_booked = 60 where id = ?", id);

        Response response = adminPut("/api/admin/events/" + id, eventJson("Gig", daysFromNow(4), 50, "25"));

        assertThat(response.status()).isEqualTo(409);
        assertThat(response.body().get("code").asString()).isEqualTo("CAPACITY_BELOW_BOOKED");
        assertThat(response.body().get("ticketsBooked").asInt()).isEqualTo(60);
    }

    @Test
    void startedEventCannotBeUpdated() {
        long id = createEvent("Gig", daysFromNow(4), 100);
        jdbc.update("update event set starts_at = now() - interval '1 hour' where id = ?", id);

        Response response = adminPut("/api/admin/events/" + id, eventJson("Gig", daysFromNow(4), 100, "25"));

        assertThat(response.status()).isEqualTo(409);
        assertThat(response.body().get("code").asString()).isEqualTo("EVENT_ALREADY_STARTED");
    }

    @Test
    void updateOfUnknownEventIs404() {
        assertThat(adminPut("/api/admin/events/424242", eventJson("x", daysFromNow(1), 1, "1")).status())
                .isEqualTo(404);
    }
}
