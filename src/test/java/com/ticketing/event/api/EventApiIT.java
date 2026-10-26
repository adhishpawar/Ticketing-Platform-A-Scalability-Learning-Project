package com.ticketing.event.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.List;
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
    void adminCreatesEventWithVenuePerformersAndTiersAndPublicCanReadIt() {
        long venueId = createVenue("Blue Hall", "Leeds");
        long headliner = createPerformer("Headliner");
        long support = createPerformer("Support act");
        Map<String, Object> body = new HashMap<>(eventJson("Jazz night", daysFromNow(7), List.of(
                tierJson(null, "VIP", "80.00", 10),
                tierJson(null, "Standing", "25.5", 300))));
        body.put("venueId", venueId);
        body.put("performerIds", List.of(headliner, support));

        Response created = adminPost("/api/admin/events", body);

        assertThat(created.status()).isEqualTo(201);
        long id = created.body().get("id").asLong();
        assertThat(created.header("Location")).isEqualTo("/api/events/" + id);

        Response detail = get("/api/events/" + id);
        assertThat(detail.status()).isEqualTo(200);
        assertThat(detail.body().get("name").asString()).isEqualTo("Jazz night");
        assertThat(detail.body().get("venue").get("name").asString()).isEqualTo("Blue Hall");
        assertThat(detail.body().get("venue").get("city").asString()).isEqualTo("Leeds");
        assertThat(detail.body().get("performers").findValuesAsString("name"))
                .containsExactly("Headliner", "Support act");
        assertThat(detail.body().get("tiers").findValuesAsString("name")).containsExactly("VIP", "Standing");
        assertThat(detail.body().get("tiers").get(1).get("price").get("amount").decimalValue()).isEqualByComparingTo("25.50");
        assertThat(detail.body().get("tiers").get(1).get("ticketsAvailable").asInt()).isEqualTo(300);
        assertThat(detail.body().get("priceFrom").get("amount").decimalValue()).isEqualByComparingTo("25.50");
        assertThat(detail.body().get("ticketsAvailable").asInt()).isEqualTo(310);
        assertThat(detail.body().get("bookable").asBoolean()).isTrue();
        assertThat(detail.body().get("startsAt").asString()).endsWith("Z");
    }

    @Test
    void adminEndpointsRequireCredentials() {
        Response response = post("/api/admin/events", eventJson("x", daysFromNow(1), 10, "1.00"));

        assertThat(response.status()).isEqualTo(401);
        assertThat(post("/api/admin/venues", Map.of("name", "x", "city", "y")).status()).isEqualTo(401);
        assertThat(post("/api/admin/performers", Map.of("name", "x")).status()).isEqualTo(401);
    }

    @Test
    void createRejectsInvalidInputWithFieldErrors() {
        Map<String, Object> bad = tierJson(null, " ", "10.123", 0);
        bad.put("price", Map.of("amount", "10.123", "currency", "XYZ"));
        Map<String, Object> body = new HashMap<>(eventJson(" ", daysFromNow(-1), List.of(bad)));
        body.remove("venueId");

        Response response = adminPost("/api/admin/events", body);

        assertThat(response.status()).isEqualTo(400);
        assertThat(response.header("Content-Type")).startsWith("application/problem+json");
        assertThat(response.body().get("code").asString()).isEqualTo("VALIDATION_FAILED");
        assertThat(response.body().get("errors").findValuesAsString("field"))
                .contains("name", "startsAt", "venueId", "tiers[0].name", "tiers[0].capacity",
                        "tiers[0].price.amount", "tiers[0].price.currencyValid");
    }

    @Test
    void createRejectsTooManyTiersDuplicatePerformersAndMixedCurrencies() {
        Map<String, Object> usd = tierJson(null, "US", "10", 5);
        usd.put("price", Map.of("amount", "10", "currency", "USD"));
        Map<String, Object> mixed = eventJson("x", daysFromNow(3), List.of(tierJson(null, "EU", "10", 5), usd));
        assertThat(adminPost("/api/admin/events", mixed).status()).isEqualTo(400);

        List<Map<String, Object>> six = java.util.stream.IntStream.range(0, 6)
                .mapToObj(i -> tierJson(null, "T" + i, "10", 5)).toList();
        assertThat(adminPost("/api/admin/events", eventJson("x", daysFromNow(3), six)).status()).isEqualTo(400);

        Map<String, Object> twins = new HashMap<>(eventJson("x", daysFromNow(3), 10, "10"));
        long performer = defaultPerformerId();
        twins.put("performerIds", List.of(performer, performer));
        assertThat(adminPost("/api/admin/events", twins).status()).isEqualTo(400);
    }

    @Test
    void createRejectsUnknownVenueAndPerformer() {
        Map<String, Object> unknownVenue = new HashMap<>(eventJson("x", daysFromNow(3), 10, "10"));
        unknownVenue.put("venueId", 999_999);
        Response noVenue = adminPost("/api/admin/events", unknownVenue);
        assertThat(noVenue.status()).isEqualTo(404);
        assertThat(noVenue.body().get("code").asString()).isEqualTo("VENUE_NOT_FOUND");

        Map<String, Object> unknownPerformer = new HashMap<>(eventJson("x", daysFromNow(3), 10, "10"));
        unknownPerformer.put("performerIds", List.of(defaultPerformerId(), 999_999));
        Response noPerformer = adminPost("/api/admin/events", unknownPerformer);
        assertThat(noPerformer.status()).isEqualTo(422);
        assertThat(noPerformer.body().get("code").asString()).isEqualTo("PERFORMER_NOT_FOUND");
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
        assertThat(namesOf(firstPage.body().get("content"))).containsExactly("sooner", "middle");
        assertThat(firstPage.body().get("page").get("totalElements").asInt()).isEqualTo(3);
        assertThat(firstPage.body().get("page").get("totalPages").asInt()).isEqualTo(2);
        assertThat(namesOf(get("/api/events?page=1&size=2").body().get("content")))
                .containsExactly("later");
        assertThat(sooner).isNotEqualTo(later).isNotEqualTo(middle);
    }

    @Test
    void listItemsShowVenuePerformersFromPriceAndAvailability() {
        long venueId = createVenue("Blue Hall", "Leeds");
        Map<String, Object> body = new HashMap<>(eventJson("Jazz night", daysFromNow(7), List.of(
                tierJson(null, "VIP", "80", 10), tierJson(null, "Standing", "20", 40))));
        body.put("venueId", venueId);
        long performerA = createPerformer("A");
        long performerB = createPerformer("B");
        body.put("performerIds", List.of(performerB, performerA));
        adminPost("/api/admin/events", body);

        JsonItem item = JsonItem.of(get("/api/events").body().get("content").get(0));

        assertThat(item.text("name")).isEqualTo("Jazz night");
        assertThat(item.node("venue").get("city").asString()).isEqualTo("Leeds");
        assertThat(item.node("performers").get(0).asString()).isEqualTo("B");
        assertThat(item.node("performers").get(1).asString()).isEqualTo("A");
        assertThat(item.node("priceFrom").get("amount").decimalValue()).isEqualByComparingTo("20.00");
        assertThat(item.node("ticketsAvailable").asInt()).isEqualTo(50);
    }

    @Test
    void venuePageListsOnlyThatVenuesUpcomingEvents() {
        long hall = createVenue("Hall", "Leeds");
        long arena = createVenue("Arena", "Bristol");
        createEventAt("hall-late", hall, daysFromNow(9));
        createEventAt("hall-soon", hall, daysFromNow(2));
        createEventAt("arena", arena, daysFromNow(3));
        long past = createEventAt("hall-past", hall, daysFromNow(4));
        jdbc.update("update event set starts_at = now() - interval '1 day' where id = ?", past);

        Response page = get("/api/venues/" + hall + "/events");

        assertThat(page.status()).isEqualTo(200);
        assertThat(namesOf(page.body().get("content"))).containsExactly("hall-soon", "hall-late");
        assertThat(get("/api/venues/999999/events").status()).isEqualTo(404);
        assertThat(get("/api/venues/999999/events").body().get("code").asString()).isEqualTo("VENUE_NOT_FOUND");
    }

    @Test
    void venuesAreListedByName() {
        createVenue("Zeta", "A");
        createVenue("Alpha", "B");

        Response page = get("/api/venues");

        assertThat(page.status()).isEqualTo(200);
        assertThat(namesOf(page.body().get("content"))).containsExactly("Alpha", "Zeta");
    }

    @Test
    void adminUpdatesEvent() {
        long id = createEvent("Gig", daysFromNow(4), 100);
        long tierId = tierIdOf(id);

        Response updated = adminPut("/api/admin/events/" + id, eventJson("Gig (late show)", daysFromNow(5),
                List.of(tierJson(tierId, "General admission", "30", 120))));

        assertThat(updated.status()).isEqualTo(200);
        assertThat(updated.body().get("name").asString()).isEqualTo("Gig (late show)");
        assertThat(updated.body().get("tiers").get(0).get("id").asLong()).isEqualTo(tierId);
        assertThat(updated.body().get("tiers").get(0).get("capacity").asInt()).isEqualTo(120);
    }

    @Test
    void updateCanAddAndRemoveUnsoldTiers() {
        long id = createEvent("Gig", daysFromNow(4), 100);
        long original = tierIdOf(id);

        Response added = adminPut("/api/admin/events/" + id, eventJson("Gig", daysFromNow(4), List.of(
                tierJson(original, "General admission", "25", 100), tierJson(null, "VIP", "90", 5))));
        assertThat(added.status()).isEqualTo(200);
        assertThat(added.body().get("tiers")).hasSize(2);

        Response removed = adminPut("/api/admin/events/" + id, eventJson("Gig", daysFromNow(4), List.of(
                tierJson(null, "Only tier", "25", 100))));
        assertThat(removed.status()).isEqualTo(200);
        assertThat(removed.body().get("tiers").findValuesAsString("name")).containsExactly("Only tier");
        assertThat(jdbc.queryForObject("select count(*) from price_tier where event_id = ?", Integer.class, id))
                .isEqualTo(1);
    }

    @Test
    void updateCannotRemoveATierThatHasBookings() {
        long id = createEvent("Gig", daysFromNow(4), 100);
        long sold = tierIdOf(id);
        jdbc.update("update price_tier set tickets_booked = 3 where id = ?", sold);

        Response response = adminPut("/api/admin/events/" + id, eventJson("Gig", daysFromNow(4), List.of(
                tierJson(null, "Replacement", "25", 100))));

        assertThat(response.status()).isEqualTo(409);
        assertThat(response.body().get("code").asString()).isEqualTo("TIER_HAS_BOOKINGS");
    }

    @Test
    void updateWithAnotherEventsTierIs404() {
        long id = createEvent("Gig", daysFromNow(4), 100);
        long other = createEvent("Other", daysFromNow(4), 100);

        Response response = adminPut("/api/admin/events/" + id, eventJson("Gig", daysFromNow(4), List.of(
                tierJson(tierIdOf(other), "General admission", "25", 100))));

        assertThat(response.status()).isEqualTo(404);
        assertThat(response.body().get("code").asString()).isEqualTo("TIER_NOT_FOUND");
    }

    @Test
    void updateCannotReduceTierCapacityBelowItsTicketsBooked() {
        long id = createEvent("Gig", daysFromNow(4), 100);
        long tierId = tierIdOf(id);
        jdbc.update("update price_tier set tickets_booked = 60 where id = ?", tierId);

        Response response = adminPut("/api/admin/events/" + id, eventJson("Gig", daysFromNow(4),
                List.of(tierJson(tierId, "General admission", "25", 50))));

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

    /** Top-level "name" of each list item (findValuesAsString would also pick up the nested venue name). */
    private static List<String> namesOf(tools.jackson.databind.JsonNode content) {
        List<String> names = new java.util.ArrayList<>();
        content.forEach(item -> names.add(item.get("name").asString()));
        return names;
    }

    private long createEventAt(String name, long venueId, java.time.Instant startsAt) {
        Map<String, Object> body = new HashMap<>(eventJson(name, startsAt, 50, "10"));
        body.put("venueId", venueId);
        Response created = adminPost("/api/admin/events", body);
        return created.body().get("id").asLong();
    }

    /** Small accessor so list-item assertions read naturally. */
    private record JsonItem(tools.jackson.databind.JsonNode node) {
        static JsonItem of(tools.jackson.databind.JsonNode node) {
            return new JsonItem(node);
        }

        String text(String field) {
            return node.get(field).asString();
        }

        tools.jackson.databind.JsonNode node(String field) {
            return node.get(field);
        }
    }
}
