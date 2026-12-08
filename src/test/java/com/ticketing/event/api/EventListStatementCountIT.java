package com.ticketing.event.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.ticketing.support.ApiIntegrationTest;
import jakarta.persistence.EntityManagerFactory;
import org.assertj.core.api.SoftAssertions;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

/**
 * Issue #9: the list endpoints must not run a SQL statement per event.
 *
 * <p>The number of statements for a list request has to be (a) the same whatever the page size,
 * which is exactly what an N+1 breaks, and (b) small: the count query, the page query with the
 * venue, one query for the page's tiers and one for its performers (docs: issue #9).
 *
 * <p>Data: 30 upcoming events over 5 venues (one venue has 23 of them), 1 to 3 tiers and 1 to 4
 * performers per event, performers drawn from a pool of 8 so some repeat within a page. Without
 * that variety an N+1 would not show.
 *
 * <p>Statements are counted with Hibernate statistics, switched on at runtime for these tests only
 * (the Spring context is shared with the other API tests).
 */
class EventListStatementCountIT extends ApiIntegrationTest {

    static final int EVENTS = 30;
    static final int PERFORMER_POOL = 8;
    /** Count query + page with venue + tiers by ids + performers by ids. */
    static final int LIST_BOUND = 4;
    /** The venue page also checks that the venue exists. */
    static final int VENUE_PAGE_BOUND = 5;
    /** Page ids + count + events with venue and category + tiers + performers. */
    static final int SEARCH_BOUND = 5;

    @Autowired
    EntityManagerFactory entityManagerFactory;

    long busyVenueId;
    List<Long> performerIds = new ArrayList<>();
    Map<Long, String> venueNames = new HashMap<>();

    @BeforeEach
    void seedAndEnableStatistics() {
        deleteAllData();
        long busy = createVenue("Venue A", "Leeds");
        List<Long> others = List.of(
                createVenue("Venue B", "Bristol"), createVenue("Venue C", "York"),
                createVenue("Venue D", "Bath"), createVenue("Venue E", "Derby"));
        busyVenueId = busy;
        for (int k = 0; k < PERFORMER_POOL; k++) {
            performerIds.add(createPerformer("P" + k));
        }
        for (int i = 0; i < EVENTS; i++) {
            // Every fourth event is at one of the other venues, the rest at the busy one.
            long venue = i % 4 == 3 ? others.get((i / 4) % others.size()) : busy;
            createListedEvent(i, venue);
        }
        statistics().setStatisticsEnabled(true);
    }

    @AfterEach
    void disableStatistics() {
        statistics().setStatisticsEnabled(false);
    }

    @Test
    void listStatementCountDoesNotGrowWithPageSizeAndStaysWithinTheBound() {
        long small = statementsFor("/api/events?page=0&size=5");
        long large = statementsFor("/api/events?page=0&size=20");

        SoftAssertions.assertSoftly(soft -> {
            soft.assertThat(large)
                    .as("statements for 20 events must equal statements for 5 events (was %d for 5, %d for 20)", small, large)
                    .isEqualTo(small);
            soft.assertThat(large).as("statements for a page of 20 events").isLessThanOrEqualTo(LIST_BOUND);
        });
    }

    @Test
    void venuePageStatementCountDoesNotGrowWithPageSizeAndStaysWithinTheBound() {
        String path = "/api/venues/" + busyVenueId + "/events";
        long small = statementsFor(path + "?page=0&size=5");
        long large = statementsFor(path + "?page=0&size=20");

        SoftAssertions.assertSoftly(soft -> {
            soft.assertThat(large)
                    .as("statements for 20 events must equal statements for 5 events (was %d for 5, %d for 20)", small, large)
                    .isEqualTo(small);
            soft.assertThat(large).as("statements for a venue page of 20 events").isLessThanOrEqualTo(VENUE_PAGE_BOUND);
        });
    }

    /** Search: page ids, count, the events, their tiers, their performers: 5, whatever the page size or sort. */
    @Test
    void searchStatementCountDoesNotGrowWithPageSizeAndStaysWithinTheBound() {
        for (String sort : List.of("date", "popularity")) {
            String path = "/api/events/search?sort=" + sort;
            long small = statementsFor(path + "&page=0&size=5");
            long large = statementsFor(path + "&page=0&size=20");

            SoftAssertions.assertSoftly(soft -> {
                soft.assertThat(large)
                        .as("search by %s: 20 events must cost what 5 cost (was %d for 5, %d for 20)", sort, small, large)
                        .isEqualTo(small);
                soft.assertThat(large).as("search by %s, page of 20", sort).isLessThanOrEqualTo(SEARCH_BOUND);
            });
        }
    }

    /** Behaviour guard for the refactor: what a list item contains and in which order. Must pass before and after. */
    @Test
    void listItemsKeepTheirContentAndOrder() {
        JsonNode content = get("/api/events?page=0&size=5").body().get("content");

        assertThat(content).hasSize(5);
        for (int i = 0; i < 5; i++) {
            JsonNode item = content.get(i);
            int performers = 1 + i % 4;
            int tiers = 1 + i % 3;
            List<String> expectedPerformers = new ArrayList<>();
            for (int k = 0; k < performers; k++) {
                expectedPerformers.add("P" + (i + k) % PERFORMER_POOL);
            }
            assertThat(item.get("name").asString()).isEqualTo(eventName(i));
            assertThat(item.get("venue").get("name").asString()).isEqualTo(venueNameOf(i));
            assertThat(strings(item.get("performers"))).as("performers of %s in billing order", eventName(i))
                    .isEqualTo(expectedPerformers);
            assertThat(item.get("priceFrom").get("amount").decimalValue()).as("lowest price of %s", eventName(i))
                    .isEqualByComparingTo(String.valueOf(10 + i));
            assertThat(item.get("ticketsAvailable").asInt()).as("tickets available of %s", eventName(i))
                    .isEqualTo(tiers * 100);
        }
    }

    private long statementsFor(String path) {
        Statistics statistics = statistics();
        get(path);                // warm-up: first-use effects are not what is being measured
        statistics.clear();
        Response response = get(path);
        assertThat(response.status()).isEqualTo(200);
        return statistics.getPrepareStatementCount();
    }

    private Statistics statistics() {
        return entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
    }

    private void createListedEvent(int i, long venueId) {
        int performers = 1 + i % 4;
        int tiers = 1 + i % 3;
        List<Long> bill = new ArrayList<>();
        for (int k = 0; k < performers; k++) {
            bill.add(performerIds.get((i + k) % PERFORMER_POOL));
        }
        List<Map<String, Object>> tierRequests = new ArrayList<>();
        for (int k = 0; k < tiers; k++) {
            // Tier 0 is the cheapest: its price (10 + i) is the event's "from" price.
            tierRequests.add(tierJson(null, "Tier " + k, (10 + 10 * k + i) + ".00", 100));
        }
        Map<String, Object> body = new HashMap<>(eventJson(eventName(i), daysFromNow(1 + i), tierRequests));
        body.put("venueId", venueId);
        body.put("performerIds", bill);
        Response created = adminPost("/api/admin/events", body);
        assertThat(created.status()).isEqualTo(201);
        venueNames.put((long) i, created.body().get("venue").get("name").asString());
    }

    private String venueNameOf(int i) {
        return venueNames.get((long) i);
    }

    private static String eventName(int i) {
        return String.format("Event %02d", i);
    }

    private static List<String> strings(JsonNode array) {
        List<String> values = new ArrayList<>();
        array.forEach(node -> values.add(node.asString()));
        return values;
    }
}
