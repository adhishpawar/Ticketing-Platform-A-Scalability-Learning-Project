package com.ticketing.event.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.ticketing.support.ApiIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/** {@code GET /api/events/search}: filters, sorting, stable paging (docs/06-stage-3-plan.md §5, S3-AC3). */
class EventSearchIT extends ApiIntegrationTest {

    long leeds;
    long york;
    long concerts;
    long comedy;
    LocalDate base;

    @BeforeEach
    void seed() {
        deleteAllData();
        leeds = createVenue("Leeds Hall", "Leeds");
        york = createVenue("York Rooms", "York");
        concerts = createCategory("Concerts");
        comedy = createCategory("Comedy");
        base = LocalDate.now(ZoneOffset.UTC).plusDays(10);
    }

    @Test
    void filtersByCityCategoryAndDateRange() {
        createAt("leeds-concert-d0", leeds, concerts, base, 20);
        createAt("leeds-comedy-d1", leeds, comedy, base.plusDays(1), 20);
        createAt("york-concert-d2", york, concerts, base.plusDays(2), 20);
        createAt("york-comedy-d5", york, comedy, base.plusDays(5), 20);

        assertThat(names("city=Leeds")).containsExactly("leeds-concert-d0", "leeds-comedy-d1");
        assertThat(names("category=" + concerts)).containsExactly("leeds-concert-d0", "york-concert-d2");
        assertThat(names("from=" + base.plusDays(1) + "&to=" + base.plusDays(2)))
                .as("both days inclusive").containsExactly("leeds-comedy-d1", "york-concert-d2");
        assertThat(names("city=York&category=" + comedy)).containsExactly("york-comedy-d5");
        assertThat(names("")).as("no filter: every upcoming event").hasSize(4);
        assertThat(names("city=Nowhere")).isEmpty();
    }

    @Test
    void cityIsMatchedWhateverItsCase() {
        createAt("gig", leeds, concerts, base, 20);

        assertThat(names("city=leeds")).containsExactly("gig");
        assertThat(names("city=LEEDS")).containsExactly("gig");
        assertThat(get("/api/events/search?city=lEeDs").body().get("page").get("totalElements").asInt())
                .as("the count uses the same rule").isEqualTo(1);
    }

    @Test
    void pastEventsAreNeverFound() {
        long past = createAt("past", leeds, concerts, base, 20);
        jdbc.update("update event set starts_at = now() - interval '1 day' where id = ?", past);
        createAt("future", leeds, concerts, base, 20);

        assertThat(names("city=Leeds")).containsExactly("future");
    }

    @Test
    void sameStartTimePagesAreStableWithNoDuplicatesOrGaps() {
        List<String> created = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            created.add("same-time-" + i);
            createAt("same-time-" + i, leeds, concerts, base, 20);   // identical start times
        }

        List<String> paged = new ArrayList<>();
        for (int page = 0; page < 4; page++) {
            paged.addAll(namesOf(get("/api/events/search?city=Leeds&size=2&page=" + page).body().get("content")));
        }

        assertThat(paged).hasSize(7).doesNotHaveDuplicates().containsExactlyInAnyOrderElementsOf(created);
        assertThat(get("/api/events/search?city=Leeds&size=2").body().get("page").get("totalElements").asInt()).isEqualTo(7);
    }

    @Test
    void sortsByTicketsSoldInTheLastThirtyDays() {
        long quiet = createAt("quiet", leeds, concerts, base, 50);
        long hot = createAt("hot", leeds, concerts, base.plusDays(3), 50);
        long warm = createAt("warm", leeds, concerts, base.plusDays(1), 50);
        book(hot, 4);
        book(hot, 3);
        book(warm, 2);
        // An old sale: outside the 30-day window, so it does not make "quiet" popular.
        book(quiet, 5);
        jdbc.update("update booking set created_at = now() - interval '40 days' where event_id = ?", quiet);

        assertThat(names("sort=popularity")).containsExactly("hot", "warm", "quiet");
        assertThat(names("sort=date")).containsExactly("quiet", "warm", "hot");
    }

    @Test
    void searchItemsHaveTheListShapePlusCategory() {
        createAt("gig", york, comedy, base, 30);

        JsonNode item = get("/api/events/search?city=York").body().get("content").get(0);

        assertThat(item.get("venue").get("city").asString()).isEqualTo("York");
        assertThat(item.get("category").get("name").asString()).isEqualTo("Comedy");
        assertThat(item.get("priceFrom").get("amount").decimalValue()).isEqualByComparingTo("25.00");
        assertThat(item.get("ticketsAvailable").asInt()).isEqualTo(30);
        assertThat(item.get("performers")).hasSize(1);
    }

    @Test
    void rejectsInvalidSearches() {
        Response badSort = get("/api/events/search?sort=cheapest");
        Response backwards = get("/api/events/search?from=" + base.plusDays(2) + "&to=" + base);
        Response badDate = get("/api/events/search?from=tomorrow");

        assertThat(badSort.status()).isEqualTo(400);
        assertThat(badSort.body().get("code").asString()).isEqualTo("INVALID_SEARCH");
        assertThat(backwards.status()).isEqualTo(400);
        assertThat(backwards.body().get("code").asString()).isEqualTo("INVALID_SEARCH");
        assertThat(badDate.status()).isEqualTo(400);
        assertThat(get("/api/events/search?size=101").status()).isEqualTo(400);
    }

    private long createAt(String name, long venueId, long categoryId, LocalDate day, int capacity) {
        Instant startsAt = day.atTime(20, 0).toInstant(ZoneOffset.UTC);
        Map<String, Object> body = new HashMap<>(eventJson(name, startsAt, capacity, "25.00"));
        body.put("venueId", venueId);
        body.put("categoryId", categoryId);
        Response created = adminPost("/api/admin/events", body);
        assertThat(created.status()).isEqualTo(201);
        return created.body().get("id").asLong();
    }

    private void book(long eventId, int quantity) {
        Response booked = customerPost("/api/events/" + eventId + "/bookings",
                Map.of("tierId", tierIdOf(eventId), "quantity", quantity));
        assertThat(booked.status()).isEqualTo(201);
    }

    private List<String> names(String query) {
        Response response = get("/api/events/search?" + query);
        assertThat(response.status()).isEqualTo(200);
        return namesOf(response.body().get("content"));
    }

    private static List<String> namesOf(JsonNode content) {
        List<String> names = new ArrayList<>();
        content.forEach(item -> names.add(item.get("name").asString()));
        return names;
    }
}
