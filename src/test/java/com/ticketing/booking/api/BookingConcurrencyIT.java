package com.ticketing.booking.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.IntFunction;

import com.ticketing.support.ApiIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

/**
 * Inventory correctness under concurrent requests (docs/02-stage-1-plan.md §6.1, AC5): real HTTP
 * through Tomcat, HikariCP and PostgreSQL, with all requests released at the same instant.
 * These are correctness tests; their timings are not performance data.
 */
class BookingConcurrencyIT extends ApiIntegrationTest {

    record Outcome(int status, String code, int quantity) {
    }

    @BeforeEach
    void clean() {
        deleteAllData();
    }

    @RepeatedTest(5)
    void lastTicketsAreSoldExactlyOnce() throws Exception {
        long eventId = createEvent("Sell-out", daysFromNow(5), 5);

        List<Outcome> outcomes = concurrently(20, i -> 1, eventId);

        assertThat(outcomes).filteredOn(o -> o.status() == 201).hasSize(5);
        assertThat(outcomes).filteredOn(o -> o.status() == 409)
                .hasSize(15)
                .allMatch(o -> "TICKETS_UNAVAILABLE".equals(o.code()));
        assertInvariant(eventId, 5);
    }

    @RepeatedTest(5)
    void mixedQuantitiesNeverExceedCapacity() throws Exception {
        long eventId = createEvent("Mixed", daysFromNow(5), 10);

        List<Outcome> outcomes = concurrently(12, i -> 1 + i % 3, eventId);

        int sold = outcomes.stream().filter(o -> o.status() == 201).mapToInt(Outcome::quantity).sum();
        assertThat(outcomes).allMatch(o -> o.status() == 201
                || (o.status() == 409 && "TICKETS_UNAVAILABLE".equals(o.code())));
        assertThat(sold).isLessThanOrEqualTo(10);
        assertInvariant(eventId, sold);
    }

    @Test
    void capacityReductionsRacingBookingsNeverLeaveTheEventOversold() throws Exception {
        long eventId = createEvent("Shrinking", daysFromNow(5), 20);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> results = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(24)) {
            for (int i = 0; i < 20; i++) {
                results.add(pool.submit(() -> {
                    start.await();
                    return post("/api/events/" + eventId + "/bookings", BookingApiIT.bookingJson("Racer", 1)).status();
                }));
            }
            for (int capacity : new int[] {8, 6, 4, 12}) {
                results.add(pool.submit(() -> {
                    start.await();
                    return adminPut("/api/admin/events/" + eventId,
                            eventJson("Shrinking", daysFromNow(5), capacity, "25")).status();
                }));
            }
            start.countDown();
            for (Future<Integer> result : results) {
                assertThat(result.get()).isIn(200, 201, 409);
            }
        }

        Integer capacity = jdbc.queryForObject("select capacity from event where id = ?", Integer.class, eventId);
        Integer booked = jdbc.queryForObject("select tickets_booked from event where id = ?", Integer.class, eventId);
        assertThat(booked).isLessThanOrEqualTo(capacity);
        assertInvariant(eventId, booked);
    }

    private List<Outcome> concurrently(int requests, IntFunction<Integer> quantityFor, long eventId) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Outcome>> futures = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(requests)) {
            for (int i = 0; i < requests; i++) {
                int quantity = quantityFor.apply(i);
                futures.add(pool.submit(() -> {
                    start.await();
                    Response response = post("/api/events/" + eventId + "/bookings",
                            BookingApiIT.bookingJson("Racer", quantity));
                    String code = response.body() != null && response.body().has("code")
                            ? response.body().get("code").asString() : null;
                    return new Outcome(response.status(), code, quantity);
                }));
            }
            start.countDown();
            List<Outcome> outcomes = new ArrayList<>();
            for (Future<Outcome> future : futures) {
                outcomes.add(future.get());
            }
            assertThat(outcomes).noneMatch(o -> o.status() >= 500);
            return outcomes;
        }
    }

    /** tickets_booked equals both the expected count and the sum of booking quantities. */
    private void assertInvariant(long eventId, int expectedBooked) {
        Integer booked = jdbc.queryForObject("select tickets_booked from event where id = ?", Integer.class, eventId);
        Integer sum = jdbc.queryForObject("select coalesce(sum(quantity), 0) from booking where event_id = ?",
                Integer.class, eventId);
        assertThat(booked).isEqualTo(expectedBooked);
        assertThat(sum).isEqualTo(expectedBooked);
    }
}
