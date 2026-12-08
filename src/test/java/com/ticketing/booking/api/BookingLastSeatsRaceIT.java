package com.ticketing.booking.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Collectors;

import javax.sql.DataSource;

import com.ticketing.support.ApiIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * "Last seats" race (merged from test/s1-concurrency-check, adapted to tiers and signed-in customers):
 * an event with one tier of capacity 50 has 48 tickets booked; three customers ask for
 * 2, 1 and 2 tickets at the same instant.
 *
 * <p>Valid outcomes: exactly one request succeeds. If a "2" wins, 50 are booked; if the "1" wins,
 * 49 are booked and both "2"s are rejected (only 1 seat is left). Anything else is a bug.
 *
 * <p>Two variants:
 * <ul>
 *   <li><b>barrier</b>: the three requests are released together by a latch (realistic timing);
 *   <li><b>forced overlap</b>: the test first locks the tier row itself, waits until PostgreSQL
 *       shows all three booking transactions blocked on that lock, then releases it. This proves
 *       the requests really were concurrent, so a pass can't be "they happened to run one by one".
 * </ul>
 */
class BookingLastSeatsRaceIT extends ApiIntegrationTest {

    static final int CAPACITY = 50;
    static final int ALREADY_BOOKED = 48;
    static final int[] QUANTITIES = {2, 1, 2};
    static final int BARRIER_ROUNDS = 100;
    static final int FORCED_ROUNDS = 20;

    record Attempt(int quantity, int status, String code, String reference, Integer ticketsAvailable, long millis) {
    }

    @Autowired
    DataSource dataSource;

    @BeforeEach
    void clean() {
        deleteAllData();
        defaultCustomerId();   // register once, before threads book concurrently
    }

    @Test
    void lastTwoSeatsWithBarrierRelease() throws Exception {
        Map<String, Integer> outcomes = new TreeMap<>();
        for (int round = 1; round <= BARRIER_ROUNDS; round++) {
            long eventId = eventWithTwoSeatsLeft("barrier-" + round);
            List<Attempt> attempts = race(eventId, null);
            verify(eventId, attempts, "barrier", round);
            outcomes.merge(outcomeKey(attempts, eventId), 1, Integer::sum);
        }
        System.out.println("RACE-SUMMARY barrier rounds=" + BARRIER_ROUNDS + " outcomes=" + outcomes);
    }

    @Test
    void lastTwoSeatsWithProvenOverlap() throws Exception {
        Map<String, Integer> outcomes = new TreeMap<>();
        for (int round = 1; round <= FORCED_ROUNDS; round++) {
            long eventId = eventWithTwoSeatsLeft("forced-" + round);
            List<Attempt> attempts;
            try (Connection holder = dataSource.getConnection()) {
                holder.setAutoCommit(false);
                try (PreparedStatement lock = holder.prepareStatement("select id from price_tier where event_id = ? for update")) {
                    lock.setLong(1, eventId);
                    lock.executeQuery();
                }
                attempts = race(eventId, () -> {
                    int waiting = awaitBlockedBookings(3, Duration.ofSeconds(20));
                    System.out.println("RACE-OVERLAP event=" + eventId + " blocked_on_row_lock=" + waiting);
                    assertThat(waiting).as("booking transactions blocked on the tier row lock").isEqualTo(3);
                    holder.commit(); // release: the three waiting transactions now proceed one at a time
                });
            }
            verify(eventId, attempts, "forced", round);
            outcomes.merge(outcomeKey(attempts, eventId), 1, Integer::sum);
        }
        System.out.println("RACE-SUMMARY forced rounds=" + FORCED_ROUNDS + " outcomes=" + outcomes);
    }

    interface Release {
        void run() throws Exception;
    }

    private List<Attempt> race(long eventId, Release afterStart) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Attempt>> futures = new ArrayList<>();
        long tierId = tierIdOf(eventId);
        try (ExecutorService pool = Executors.newFixedThreadPool(QUANTITIES.length)) {
            for (int quantity : QUANTITIES) {
                futures.add(pool.submit(() -> {
                    start.await();
                    long t0 = System.nanoTime();
                    Response r = customerPost("/api/events/" + eventId + "/bookings", BookingApiIT.bookingJson(tierId, "Racer", quantity));
                    long ms = (System.nanoTime() - t0) / 1_000_000;
                    String code = r.body() != null && r.body().has("code") ? r.body().get("code").asString() : null;
                    String ref = r.body() != null && r.body().has("reference") ? r.body().get("reference").asString() : null;
                    Integer available = r.body() != null && r.body().has("ticketsAvailable")
                            ? r.body().get("ticketsAvailable").asInt() : null;
                    return new Attempt(quantity, r.status(), code, ref, available, ms);
                }));
            }
            start.countDown();
            if (afterStart != null) {
                afterStart.run();
            }
            List<Attempt> attempts = new ArrayList<>();
            for (Future<Attempt> f : futures) {
                attempts.add(f.get());
            }
            return attempts;
        }
    }

    private void verify(long eventId, List<Attempt> attempts, String variant, int round) {
        int booked = jdbc.queryForObject("select tickets_booked from price_tier where event_id = ?", Integer.class, eventId);
        int rowsSum = jdbc.queryForObject("select coalesce(sum(quantity),0) from booking where event_id = ?", Integer.class, eventId);
        List<Attempt> accepted = attempts.stream().filter(a -> a.status() == 201).toList();
        List<Attempt> rejected = attempts.stream().filter(a -> a.status() == 409).toList();
        int acceptedQty = accepted.stream().mapToInt(Attempt::quantity).sum();

        System.out.println("RACE " + variant + " round=" + round + " event=" + eventId
                + " attempts=" + attempts.stream()
                        .map(a -> a.quantity() + ":" + a.status() + (a.code() != null ? "/" + a.code() : "")
                                + (a.ticketsAvailable() != null ? "(avail=" + a.ticketsAvailable() + ")" : "")
                                + "@" + a.millis() + "ms")
                        .collect(Collectors.joining(" "))
                + " booked=" + booked + " rows_sum=" + rowsSum);

        // Successful vs rejected
        assertThat(accepted).as("exactly one booking accepted").hasSize(1);
        assertThat(rejected).as("the other two rejected").hasSize(2)
                .allMatch(a -> "TICKETS_UNAVAILABLE".equals(a.code()));
        assertThat(attempts).as("no server errors").noneMatch(a -> a.status() >= 500);
        // Overbooking
        assertThat(booked).as("never above capacity").isLessThanOrEqualTo(CAPACITY).isIn(49, 50);
        // Consistency: DB counter = rows = API view
        assertThat(booked).isEqualTo(ALREADY_BOOKED + acceptedQty);
        assertThat(rowsSum).isEqualTo(booked);
        String reference = accepted.getFirst().reference();
        assertThat(jdbc.queryForObject("select count(*) from booking where reference = ?", Integer.class, reference))
                .as("accepted reference exists in DB").isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from booking where event_id = ?", Integer.class, eventId))
                .as("rejected requests created no rows").isEqualTo(2); // seed row + the accepted one
        // The rejection message reports what was really left at that moment (0 or 1)
        assertThat(rejected).allMatch(a -> a.ticketsAvailable() != null && a.ticketsAvailable() == CAPACITY - booked
                || a.ticketsAvailable() != null && a.ticketsAvailable() < a.quantity());
        assertThat(get("/api/events/" + eventId).body().get("ticketsAvailable").asInt()).isEqualTo(CAPACITY - booked);
    }

    private String outcomeKey(List<Attempt> attempts, long eventId) {
        int winner = attempts.stream().filter(a -> a.status() == 201).mapToInt(Attempt::quantity).sum();
        int booked = jdbc.queryForObject("select tickets_booked from price_tier where event_id = ?", Integer.class, eventId);
        return "winner_qty=" + winner + ",final_booked=" + booked;
    }

    private long eventWithTwoSeatsLeft(String name) {
        long eventId = createEvent(name, daysFromNow(10), CAPACITY);
        // 48 already sold: one existing booking row, counter kept consistent with it
        jdbc.update("""
                insert into booking (reference, event_id, price_tier_id, customer_id, customer_name, customer_email,
                                     quantity, unit_price_amount, unit_price_currency, created_at)
                values (?, ?, ?, ?, 'Earlier buyers', 'earlier@example.com', ?, 25.00, 'EUR', now())
                """, String.format("SEED%06d", eventId % 1_000_000), eventId, tierIdOf(eventId), defaultCustomerId(),
                ALREADY_BOOKED);
        jdbc.update("update price_tier set tickets_booked = ? where event_id = ?", ALREADY_BOOKED, eventId);
        return eventId;
    }

    private int awaitBlockedBookings(int expected, Duration timeout) throws InterruptedException {
        Instant deadline = Instant.now().plus(timeout);
        int waiting = 0;
        while (Instant.now().isBefore(deadline)) {
            waiting = jdbc.queryForObject("""
                    select count(*) from pg_stat_activity
                    where datname = current_database() and wait_event_type = 'Lock' and query ilike '%for no key update%'
                    """, Integer.class);
            if (waiting >= expected) {
                return waiting;
            }
            Thread.sleep(20);
        }
        return waiting;
    }
}
