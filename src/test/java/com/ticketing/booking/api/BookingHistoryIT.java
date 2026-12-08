package com.ticketing.booking.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.ticketing.support.ApiIntegrationTest;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

/** {@code GET /api/me/bookings} (docs/06-stage-3-plan.md §5, S3-AC4). */
class BookingHistoryIT extends ApiIntegrationTest {

    static final String OTHER_EMAIL = "someone-else@example.com";
    static final String OTHER_PASSWORD = "another-long-password";

    long eventId;

    @BeforeEach
    void clean() {
        deleteAllData();
        defaultCustomerId();
        registerCustomer("Someone Else", OTHER_EMAIL, OTHER_PASSWORD);
        eventId = createEvent("Jazz night", daysFromNow(7), 100);
    }

    @Test
    void showsOnlyTheSignedInCustomersBookingsNewestFirst() {
        List<String> mine = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            mine.add(book(CUSTOMER_EMAIL, CUSTOMER_PASSWORD, 1 + i));
        }
        book(OTHER_EMAIL, OTHER_PASSWORD, 1);

        Response history = customerGet(CUSTOMER_EMAIL, CUSTOMER_PASSWORD, "/api/me/bookings");

        assertThat(history.status()).isEqualTo(200);
        assertThat(references(history.body().get("content"))).containsExactly(mine.get(2), mine.get(1), mine.get(0));
        JsonNode newest = history.body().get("content").get(0);
        assertThat(newest.get("event").get("name").asString()).isEqualTo("Jazz night");
        assertThat(newest.get("tier").get("name").asString()).isEqualTo("General admission");
        assertThat(newest.get("quantity").asInt()).isEqualTo(3);
    }

    @Test
    void pagesThroughTheHistoryWithoutDuplicates() {
        List<String> mine = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            mine.add(book(CUSTOMER_EMAIL, CUSTOMER_PASSWORD, 1));
        }

        List<String> paged = new ArrayList<>();
        for (int page = 0; page < 3; page++) {
            paged.addAll(references(customerGet(CUSTOMER_EMAIL, CUSTOMER_PASSWORD,
                    "/api/me/bookings?size=2&page=" + page).body().get("content")));
        }

        assertThat(paged).hasSize(5).doesNotHaveDuplicates().containsExactlyInAnyOrderElementsOf(mine);
    }

    @Test
    void anEmptyHistoryIsAnEmptyPage() {
        Response history = customerGet(OTHER_EMAIL, OTHER_PASSWORD, "/api/me/bookings");

        assertThat(history.status()).isEqualTo(200);
        assertThat(history.body().get("content")).isEmpty();
        assertThat(history.body().get("page").get("totalElements").asInt()).isZero();
    }

    /** Sign-in lookup + page + count + events + tiers: the same for 2 and 5 bookings (no N+1). */
    @Test
    void historyStatementCountDoesNotGrowWithPageSize() {
        for (int i = 0; i < 5; i++) {
            book(CUSTOMER_EMAIL, CUSTOMER_PASSWORD, 1);
        }
        long small = statementsFor("/api/me/bookings?size=2");
        long large = statementsFor("/api/me/bookings?size=5");

        assertThat(large).as("was %d for 2 bookings, %d for 5", small, large).isEqualTo(small).isLessThanOrEqualTo(5);
    }

    @Test
    void historyRequiresASignedInCustomer() {
        assertThat(get("/api/me/bookings").status()).isEqualTo(401);
        assertThat(customerGet(CUSTOMER_EMAIL, "wrong-password-here", "/api/me/bookings").status()).isEqualTo(401);
        assertThat(customerGet(ADMIN_USER, ADMIN_PASSWORD, "/api/me/bookings").status())
                .as("the admin is not a customer").isEqualTo(403);
    }

    @Autowired
    EntityManagerFactory entityManagerFactory;

    private long statementsFor(String path) {
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.setStatisticsEnabled(true);
        try {
            customerGet(CUSTOMER_EMAIL, CUSTOMER_PASSWORD, path);   // warm-up
            statistics.clear();
            assertThat(customerGet(CUSTOMER_EMAIL, CUSTOMER_PASSWORD, path).status()).isEqualTo(200);
            return statistics.getPrepareStatementCount();
        } finally {
            statistics.setStatisticsEnabled(false);
        }
    }

    private String book(String email, String password, int quantity) {
        Response booked = customerPost(email, password, "/api/events/" + eventId + "/bookings",
                Map.of("tierId", tierIdOf(eventId), "quantity", quantity));
        assertThat(booked.status()).isEqualTo(201);
        return booked.body().get("reference").asString();
    }

    private static List<String> references(JsonNode content) {
        List<String> references = new ArrayList<>();
        content.forEach(item -> references.add(item.get("reference").asString()));
        return references;
    }
}
