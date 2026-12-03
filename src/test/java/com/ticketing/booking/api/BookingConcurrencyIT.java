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
 * Inventory correctness under concurrent requests (docs/02-stage-1-plan.md §6.1, AC5; per tier since Stage 2): real HTTP
 * through Tomcat, HikariCP and PostgreSQL, with all requests released at the same instant.
 * These are correctness tests; their timings are not performance data.
 */
class BookingConcurrencyIT extends ApiIntegrationTest {

    record Outcome(int status, String code, int quantity) {
    }

    @BeforeEach
    void clean() {
        deleteAllData();
        defaultCustomerId();   // register once, before threads book concurrently
    }

    @RepeatedTest(5)
    void lastTicketsAreSoldExactlyOnce() throws Exception {
        long eventId = createEvent("Sell-out", daysFromNow(5), 5);

        List<Outcome> outcomes = concurrently(20, i -> 1, eventId, tierIdOf(eventId));

        assertThat(outcomes).filteredOn(o -> o.status() == 201).hasSize(5);
        assertThat(outcomes).filteredOn(o -> o.status() == 409)
                .hasSize(15)
                .allMatch(o -> "TICKETS_UNAVAILABLE".equals(o.code()));
        assertInvariant(eventId, 5);
    }

    @RepeatedTest(5)
    void mixedQuantitiesNeverExceedCapacity() throws Exception {
        long eventId = createEvent("Mixed", daysFromNow(5), 10);

        List<Outcome> outcomes = concurrently(12, i -> 1 + i % 3, eventId, tierIdOf(eventId));

        int sold = outcomes.stream().filter(o -> o.status() == 201).mapToInt(Outcome::quantity).sum();
        assertThat(outcomes).allMatch(o -> o.status() == 201
                || (o.status() == 409 && "TICKETS_UNAVAILABLE".equals(o.code())));
        assertThat(sold).isLessThanOrEqualTo(10);
        assertInvariant(eventId, sold);
    }

    @RepeatedTest(5)
    void twoTiersOfOneEventAreBookedConcurrentlyEachWithinItsOwnCapacity() throws Exception {
        long eventId = createEvent("Two tiers", daysFromNow(5), 5);
        long standing = tierIdOf(eventId);
        adminPut("/api/admin/events/" + eventId, eventJson("Two tiers", daysFromNow(5), List.of(
                tierJson(standing, "Standing", "20", 5), tierJson(null, "VIP", "80", 3))));
        long vip = jdbc.queryForObject("select id from price_tier where event_id = ? and name = 'VIP'", Long.class, eventId);

        CountDownLatch start = new CountDownLatch(1);
        List<Future<Outcome>> standingResults = new ArrayList<>();
        List<Future<Outcome>> vipResults = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(24)) {
            for (int i = 0; i < 12; i++) {
                standingResults.add(pool.submit(() -> book(start, eventId, standing, 1)));
                vipResults.add(pool.submit(() -> book(start, eventId, vip, 1)));
            }
            start.countDown();
            assertThat(accepted(standingResults)).isEqualTo(5);
            assertThat(accepted(vipResults)).isEqualTo(3);
        }

        assertTierInvariant(standing, 5);
        assertTierInvariant(vip, 3);
    }

    @Test
    void capacityReductionsRacingBookingsNeverLeaveTheTierOversold() throws Exception {
        long eventId = createEvent("Shrinking", daysFromNow(5), 20);
        long tierId = tierIdOf(eventId);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> results = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(24)) {
            for (int i = 0; i < 20; i++) {
                results.add(pool.submit(() -> {
                    start.await();
                    return customerPost("/api/events/" + eventId + "/bookings", BookingApiIT.bookingJson(tierId, "Racer", 1)).status();
                }));
            }
            for (int capacity : new int[] {8, 6, 4, 12}) {
                results.add(pool.submit(() -> {
                    start.await();
                    return adminPut("/api/admin/events/" + eventId, eventJson("Shrinking", daysFromNow(5),
                            List.of(tierJson(tierId, "General admission", "25", capacity)))).status();
                }));
            }
            start.countDown();
            for (Future<Integer> result : results) {
                assertThat(result.get()).isIn(200, 201, 409);
            }
        }

        Integer capacity = jdbc.queryForObject("select capacity from price_tier where id = ?", Integer.class, tierId);
        Integer booked = jdbc.queryForObject("select tickets_booked from price_tier where id = ?", Integer.class, tierId);
        assertThat(booked).isLessThanOrEqualTo(capacity);
        assertTierInvariant(tierId, booked);
    }

    private List<Outcome> concurrently(int requests, IntFunction<Integer> quantityFor, long eventId, long tierId)
            throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Outcome>> futures = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(requests)) {
            for (int i = 0; i < requests; i++) {
                int quantity = quantityFor.apply(i);
                futures.add(pool.submit(() -> book(start, eventId, tierId, quantity)));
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

    private Outcome book(CountDownLatch start, long eventId, long tierId, int quantity) throws InterruptedException {
        start.await();
        Response response = customerPost("/api/events/" + eventId + "/bookings",
                BookingApiIT.bookingJson(tierId, "Racer", quantity));
        String code = response.body() != null && response.body().has("code")
                ? response.body().get("code").asString() : null;
        return new Outcome(response.status(), code, quantity);
    }

    private long accepted(List<Future<Outcome>> results) throws Exception {
        long accepted = 0;
        for (Future<Outcome> result : results) {
            Outcome outcome = result.get();
            assertThat(outcome.status()).isIn(201, 409);
            if (outcome.status() == 201) {
                accepted++;
            }
        }
        return accepted;
    }

    /** The event's sold counter equals both the expected count and the sum of its bookings' quantities. */
    private void assertInvariant(long eventId, int expectedBooked) {
        assertTierInvariant(tierIdOf(eventId), expectedBooked);
    }

    private void assertTierInvariant(long tierId, int expectedBooked) {
        Integer booked = jdbc.queryForObject("select tickets_booked from price_tier where id = ?", Integer.class, tierId);
        Integer sum = jdbc.queryForObject("select coalesce(sum(quantity), 0) from booking where price_tier_id = ?",
                Integer.class, tierId);
        assertThat(booked).isEqualTo(expectedBooked);
        assertThat(sum).isEqualTo(expectedBooked);
    }
}
