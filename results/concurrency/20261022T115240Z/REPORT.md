# Concurrency Check — Stage 1 booking system

| | |
|---|---|
| Date | 2026-10-22 |
| Code | Stage 1 (`main`), booking locks the event row (`TicketInventory` → `findByIdForUpdate`) |
| Status | **Not committed** (logs and outcomes only, as requested) |
| Verdict | **No concurrency bug detected.** Inventory stays correct under concurrent reservations. The tests are proven able to detect the bug, because they fail when the lock is removed |

---

## Question

Does the booking system handle concurrent reservations correctly? The critical invariant is **total allocated tickets ≤ capacity N**, and the database must agree with the API responses.

## Test A: "last seats" race (deterministic, JUnit, real HTTP + PostgreSQL)

**Scenario (exactly as asked):**
- An event with capacity 50 has 48 tickets already booked, so 2 seats are left.
- Three users request **2, 1 and 2** tickets at the same instant.

**Only two outcomes are valid:**
- A "2" wins: 50 booked, the other two are rejected.
- The "1" wins: 49 booked, and both "2"s are rejected because only 1 seat is left.

**Variants:**

| Variant | How the requests are made concurrent | Rounds |
|---|---|---|
| Barrier | Released together by a start latch (realistic timing) | 100 |
| Forced overlap | The test locks the row first, waits until PostgreSQL shows **all 3 booking transactions blocked on the lock**, then releases it. That **proves** they were concurrent | 20 |

**Results (MEASURED RESULT), with the lock in place:**

| Variant | Rounds passed | Outcome "2" wins → 50 booked | Outcome "1" wins → 49 booked | Overlap proven |
|---|---|---|---|---|
| Barrier | **100 / 100** | 62 | 38 | n/a |
| Forced overlap | **20 / 20** | 14 | 6 | **20 / 20 rounds: 3 transactions blocked on the row lock** |

The outcome split is close to chance: 2 of the 3 requests are "2"s, so "2 wins" is expected about 67% of the time.

**Checks per round (all passed in all 120 rounds):**

| Question | Result |
|---|---|
| Successful bookings | Exactly **1** accepted (201) |
| Rejected bookings | Exactly **2** rejected (409 `TICKETS_UNAVAILABLE`), **0** server errors |
| Overbooking | Final `tickets_booked` ∈ {49, 50}, **never > 50** |
| Data consistency | `tickets_booked` = 48 + accepted quantity = Σ booking rows; the accepted reference exists in the DB; rejected requests created no rows; `ticketsAvailable` in each 409 = the real remaining seats (0 or 1); `GET /api/events/{id}` agrees |

**Sample rounds** (`quantity:status@latency`):

```
barrier r1: 2:201@18ms  1:409(avail=0)@22ms  2:409(avail=0)@24ms   booked=50 rows=50
barrier r3: 2:409(avail=1)@21ms  1:201@18ms  2:409(avail=1)@24ms   booked=49 rows=49
forced  r1: 2:409(avail=0)@293ms 1:409(avail=0)@292ms 2:201@282ms  booked=50 rows=50
```

The latencies show the lock serialising the requests: winner 18 ms, then 22 ms, then 24 ms. Each request waits for the previous transaction to commit.

Files: `testA-with-lock.log` (full test output) and `testA-rounds.txt` (all 120 rounds).

## Test B: contention burst (k6, 200 users at once)

**Scenario:**
- **same:** 200 users book the same event (capacity 50) at the same instant, with quantities 1–4.
- **spread (control):** the identical burst, but each user books their own event, so there's no shared lock.
- 5 rounds each, on a fresh app JVM. Lock waits are sampled every 50 ms.

**Results (MEASURED RESULT), with the lock in place: PASS, all correctness checks in all rounds:**

| Mode | Round | Accepted | Rejected | 5xx | Tickets booked / capacity | p50 (ms) | p95 (ms) | Peak lock waiters |
|---|---|---|---|---|---|---|---|---|
| same | 1 | 18 | 182 | 0 | **50 / 50** | 2812 | 3505 | 9 |
| same | 2 | 17 | 183 | 0 | **50 / 50** | 1264 | 1806 | 8 |
| same | 3 | 21 | 179 | 0 | **50 / 50** | 930 | 1325 | 7 |
| same | 4 | 18 | 182 | 0 | **50 / 50** | 815 | 1183 | 8 |
| same | 5 | 24 | 176 | 0 | **50 / 50** | 620 | 1107 | 8 |
| spread | 1–5 | 200 each | 0 | 0 | 500 / 10,000 per round | 1112 → 346 | 1882 → 628 | 0 |

- Every accepted reference exists in the database with the right event and quantity.
- Rejected requests left no rows.
- The counter equals the booking rows.
- Seats were used up before rejections started.
- `verify-invariants.sql`: **0 violations**.

**Response time under concurrent load:**

1. **Latency rises sharply under a 200-request burst in *both* modes** (hundreds of ms to seconds), compared with about 10 ms p95 at the Stage 1 baseline load. The main queue is the **database connection pool**, not the row lock:
   - pool-acquire waits peaked at about **3.4 s**;
   - only **7–9** transactions were ever waiting on the row lock at the same time.

   The pool has 10 connections, so at most about 9 requests can even reach the lock; the other ~190 wait for a connection first.
2. **The shared row lock adds a further cost on top.** In the warmer rounds 4–5, same-event p50 was 815 / 620 ms against 491 / 346 ms for spread, **≈ 1.7× slower**. Bookings for one event execute one at a time.
3. **Latency falls round by round in both modes** (2.8 s → 0.6 s). That's **JIT warm-up**: each run starts a fresh JVM with no warm-up phase. Rounds 1–2 overstate steady-state latency.

Files: `testB-with-lock/` (k6 logs with one RESULT line per request, k6 summaries, 50 ms lock samples, pool peaks, DB snapshots, `summary.md`).

## Test C: negative control (lock removed locally, never committed)

`findByIdForUpdate` was replaced by a plain `findById`, and both tests were re-run.

| Test | Result without lock |
|---|---|
| A, barrier | **Fails in round 1:** all 3 requests accepted (5 tickets for 2 seats). Booking rows sum to **53**, but the counter says 50 (lost update) |
| B, same event | **FAIL:** **184 / 186 of 200** requests accepted for 50 seats; the counter is corrupted by lost updates (36 in round 2); `verify-invariants.sql` reports 2 violations |

So the tests do detect the concurrency bug they guard against. After the control, the lock was restored (`git diff` shows no source change), and the app image was rebuilt with the lock.

Files: `testC-testA-without-lock.log`, `testC-testB-without-lock/`, `testC-testB-without-lock.log`.

---

## Conclusions

| Question | Answer |
|---|---|
| Is a concurrency bug present? | **No** (MEASURED: 120 race rounds + 5 burst rounds, 0 violations). The row lock serialises reservations per event |
| Successful bookings | Last-seats race: always exactly 1. Burst: 17–24 per round, filling exactly 50 seats |
| Rejected bookings | All the rest, each a clean 409 `TICKETS_UNAVAILABLE`; no 5xx |
| Overbooking | Never. Max booked = 50 / 50 |
| Data consistency | DB counter = booking rows = API responses = accepted quantities, in every round |
| Latency under concurrency | Rises steeply in a 200-user burst. Primarily connection-pool queueing (10 connections), secondarily per-event lock serialisation (≈ 1.7×). Plus cold-JVM effects |

## Findings worth carrying forward (not Stage 1 problems)

Stage 1's expected load is about 5 req/s, so none of these is a Stage 1 defect. No GitHub issue has been opened. These are inputs for **Stage 4 (big on-sales)**:

1. **F1, connection-pool queueing under a burst.** With 200 simultaneous bookings, requests waited up to about 3.4 s for one of 10 connections. Per the project rules, the pool will **not** simply be enlarged; Stage 4 will investigate why connections are held, and for how long, under contention.
2. **F2, per-event serialisation.** Bookings for a hot event run one at a time behind the row lock: correct, but about 1.7× slower than independent bookings here. This is the contention concern from plan §6.2, now measured for the first time.
3. **F3, measurement hygiene.** Burst tests need a warm-up phase; rounds 1–2 here are inflated by JIT warm-up.
4. **F4, a technical fact found along the way.** Hibernate 7's PostgreSQL dialect implements `PESSIMISTIC_WRITE` as **`SELECT … FOR NO KEY UPDATE`**, a lighter row lock than `FOR UPDATE` that still serialises concurrent bookings (proven by Test A's forced-overlap variant).

## Limitations

- Laptop environment, with the app pinned to 2 CPUs. The absolute latencies aren't production-representative.
- Pool-peak values come from Micrometer's decaying `_max` gauges. They can carry over between rounds that are less than 2 minutes apart, so treat them as "peak during the run", not per round.
- Test A uses 3 requests per race, which proves logical correctness. Test B covers higher concurrency.

## Uncommitted files created for this check

| File | Purpose |
|---|---|
| `src/test/java/com/ticketing/booking/api/BookingLastSeatsRaceIT.java` | Test A |
| `loadtest/k6/contention.js`, `loadtest/run-contention.sh`, `loadtest/contention_check.py` | Test B harness |
| `results/concurrency/20261022T115240Z/` | This report and the per-test summaries (raw logs not committed) |

## Note on raw evidence

Only this report and the `summary.md` / `summary.json` files are committed. The raw k6 logs, JSON summaries, lock samples, pool peaks, JFR/GC files and the Test A logs stay on the author's machine. They can be regenerated with `loadtest/run-contention.sh` and `BookingLastSeatsRaceIT`.
