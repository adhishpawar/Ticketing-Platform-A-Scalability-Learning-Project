# Stage 1 — Performance & Evaluation Report: Healthy Baseline

| | |
|---|---|
| **Report ID** | PER-S1-001 |
| **Stage / release** | Stage 1: one venue, pay at the door · commit `2b919f8` (code measured) |
| **Date** | 2026-10-21 |
| **Status** | Final |
| **Verdict** | **PASS WITH OBSERVATIONS.** The baseline is healthy and reproducible. One tail-latency observation (§8, O4) is recorded but not acted on |

Format: `docs/templates/performance-report.md`. Plan and acceptance criteria: `docs/02-stage-1-plan.md`.

---

## 1. Executive summary

Stage 1 delivers the approved MVP: an admin creates and updates events, and customers list events, view one, book 1–10 tickets (payable at the door) and look a booking up by its reference. It's a modular monolith (Spring Boot 4.1.1, Java 21) on PostgreSQL 18.6.

Under the agreed baseline workload (50 users, exponential think time with a 10 s mean) the system was measured in **three identical 10-minute steady-state runs**:

- **Throughput:** 5.09–5.12 req/s, within 2.4% of the queueing-model prediction.
- **Client latency:** p50 4.5–4.7 ms, **p95 8.9–10.2 ms**, p99 12.5–15.6 ms.
- **Errors:** zero unexpected statuses.
- **Correctness:** zero inventory-invariant violations.
- **Utilisation:** every resource is below 1% to 6% average use. Nothing is saturated, queued or contended.

This is the healthy reference point for Stage 2. The only notable observation: the slowest request in each run (103–207 ms) coincides in magnitude with occasional 130–194 ms G1 young-generation pauses. That's a hypothesis to watch, not a Stage 1 problem.

## 2. Objectives and scope

**Questions this test answers:**
1. Does the Stage 1 system behave predictably under its initial expected workload?
2. Are the measurements reproducible enough to serve as the baseline later stages are compared against?
3. Does inventory stay correct under real traffic, not just in tests?

| In scope | Out of scope (why) |
|---|---|
| `GET /api/events`, `GET /api/events/{id}`, `POST /api/events/{id}/bookings`, `GET /api/bookings/{reference}` | Admin endpoints: not part of customer traffic, so excluded from the workload (assumption A3) |
| Steady-state behaviour at the baseline load | Capacity limits, stress, spikes, soak: those belong to the stages where load grows (`01-evolution-proposal.md`) |
| Correctness under concurrent load | Per-event lock contention: the workload spreads bookings over 180 events, so this test **cannot** measure it (plan §6.2) |

## 3. System under test

```
k6 ──HTTP──► Spring Boot 4.1.1 (1 JVM) ─────────JDBC──────────► PostgreSQL 18.6
               ├── event    (catalogue, capacity, TicketInventory)
               ├── booking  (bookings, references)
               └── shared   (Money, errors, security, clock)
               :8081 actuator/prometheus ◄── Prometheus 3.13.4 (scrape 5 s)
```

| Component | Version / configuration | Source |
|---|---|---|
| Java runtime | Temurin 21.0.12 JRE (container) | `environment.txt` |
| Spring Boot / Framework | 4.1.1 / 7.0.9 | Boot BOM |
| Hibernate / HikariCP / Flyway | 7.4.5 / 7.0.2 / 12.4.0 | Boot BOM |
| Tomcat | 11.0.24, defaults (200 max threads) | Boot BOM |
| HikariCP | defaults: **10** connections | FACT (HikariCP README); `hikaricp_connections_max` = 10 |
| JVM flags | `-Xms512m -Xmx512m -XX:+UseG1GC -Duser.timezone=UTC`, GC log, default JFR | `compose.yaml` |
| Open Session in View | disabled | `application.yml` |
| Booking concurrency control | `SELECT … FOR UPDATE` on the event row | plan §6.1 |

## 4. Test environment

| Item | Value |
|---|---|
| Host | Laptop: Intel i5-11300H (4 cores / 8 threads), 7.7 GB RAM, Windows 11, Docker Desktop 27.4.0 (WSL2 VM: 8 CPUs, 3.9 GB) |
| Isolation | Disjoint cpusets: **k6 0–1 · app 2–3 · PostgreSQL 4–5 · Prometheus 6**. Memory limits 256 MB / 1 GB / 1 GB / 256 MB |
| Network | Docker bridge on one host (≈ 0 network latency, which is unrealistic; see §11) |
| Per-run hygiene | Fresh app JVM; tables reset and reseeded; `ANALYZE`; `pg_stat_statements` and `pg_stat_*` reset; 2-minute warm-up excluded from analysis |

## 5. Workload model (all ASSUMPTIONS, from plan §10)

| Parameter | Value |
|---|---|
| Users | **50** virtual users, closed model (`constant-vus`) |
| User behaviour | Loop: think ~Exp(mean **10 s**), then one action |
| Mix | list events 60% · view event 30% · book 8% (1/2/3/4 tickets at 40/35/15/10%) · view booking 2% |
| Dataset | 360 events (180 past, 180 upcoming), **46,630 bookings**, 102,646 tickets, **17 MB**. Deterministic (`seed-stage1.sql`); upcoming events ≤ 70% full |
| Run shape | Warm-up: ramp 1 min + hold 1 min. **Steady: 10 min.** Analysis window: steady trimmed to 580 s |
| Repetitions | 3 |
| **Prediction** | Interactive Response Time Law, X = N ÷ (Z + R) = 50 ÷ (10 + 0.005) ≈ **5.00 req/s** |

## 6. Results

### 6.1 Run validity: all checks pass in all runs

| Check | Run 1 | Run 2 | Run 3 |
|---|---|---|---|
| Zero unexpected HTTP statuses | PASS | PASS | PASS |
| All k6 checks passed | PASS | PASS | PASS |
| Measured X within 10% of model | PASS (1.018) | PASS (1.024) | PASS (1.023) |
| Load generator CPU < 70% of its 2 CPUs | PASS (max 2.0%) | PASS (2.6%) | PASS (1.5%) |
| Inventory invariants hold | PASS (0) | PASS (0) | PASS (0) |

### 6.2 Throughput (MEASURED RESULT)

| | Run 1 | Run 2 | Run 3 | Predicted |
|---|---|---|---|---|
| X, server-side in window (req/s) | 5.09 | 5.12 | 5.11 | 5.00 |
| Requests in the k6 steady scenario | 3,087 | 3,094 | 3,089 | — |

The measured rate is about 2% above prediction in every run. That's consistent with k6 iteration overhead and the trimmed window, and well inside run noise. The load generator behaved as modelled.

### 6.3 Latency: client side (k6, ms)

| Run | Mean | p50 | p90 | p95 | p99 | Max |
|---|---|---|---|---|---|---|
| 1 | 5.4 | 4.5 | 8.4 | 10.2 | 15.6 | 103.0 |
| 2 | 5.2 | 4.5 | 7.8 | 8.9 | 12.5 | 166.7 |
| 3 | 5.6 | 4.7 | 8.7 | 10.2 | 14.2 | 207.0 |

Per endpoint, run 1 shown with the run 2/3 ranges in brackets. Percentiles are only meaningful with enough samples, so counts are given.

| Endpoint | Samples | Mean | p50 | p95 | p99 | Max |
|---|---|---|---|---|---|---|
| `GET /api/events` | 1,860 | 5.6 | 4.9 | 9.7 [8.0–8.7] | 15.4 [11.8–11.9] | 103.0 [166.7–207.0] |
| `GET /api/events/{id}` | 906 | 3.7 | 3.2 | 6.0 [5.1–5.3] | 10.0 [7.2] | 47.4 [9.3–157.0] |
| `POST /api/events/{id}/bookings` | 261 | 9.6 | 8.5 | 14.9 [13.0–14.6] | 25.0 [16.3–18.8] | 48.6 [22.7–138.0] |
| `GET /api/bookings/{reference}` | 60 | 4.6 | 4.0 | 8.5 [6.4–7.2] | *(n≈60: not meaningful)* | 9.7 [8.7–29.3] |

### 6.4 Latency: server side (Micrometer histogram, ms)

| | Run 1 | Run 2 | Run 3 |
|---|---|---|---|
| p50 / p95 / p99 | 3.6 / 8.4 / 12.1 | 3.6 / 8.0 / 11.1 | 3.7 / 9.4 / 12.8 |

The client-side and server-side medians differ by about 1 ms: the HTTP and Docker networking overhead. Server-side percentiles are interpolated within histogram buckets, so they're approximate.

### 6.5 Errors

**Zero** 4xx/5xx in the analysis window across 8,883 server-observed requests (runs 1–3: 200 ×8,129, 201 ×754). Zero booking conflicts (409), as the dataset was designed for.

### 6.6 Resource utilisation: application

| Metric | Run 1 | Run 2 | Run 3 | Reading |
|---|---|---|---|---|
| Container CPU avg / max (% of one CPU) | 4.9 / 33.8 | 4.0 / 23.7 | 5.5 / 40.4 | Under 3% of the 2 allocated CPUs on average |
| Process CPU avg (Micrometer, % of available CPUs) | 2.5 | 2.4 | 2.5 | |
| Heap used max (MB of 512) | 346.5 | 327.0 | 328.8 | Sawtooth; about 40 MB live after GC |
| GC pauses in window: count / total / max (ms) | 1 / 42.5 / 42.5 | 2 / 286.5 / 155.8 | 2 / 341.2 / 193.7 | G1, 0 Full GCs; GC time ≈ 0.05% of wall time |
| Requests in flight, time-averaged (Little's Law) | 0.021 | 0.021 | 0.023 | Matches X × R_server |
| JVM live threads max / BLOCKED max | 41 / 0 | 41 / 0 | 41 / 0 | No lock contention in the JVM |
| Tomcat current threads max (of 200) | 10 | 10 | 10 | |
| Hikari connections in use, time-averaged (of 10) | 0.011 | 0.011 | 0.012 | About 0.1% pool utilisation |
| Hikari pending max / timeouts | 0 / 0 | 0 / 0 | 0 / 0 | No connection waits |
| Hikari acquire mean / p99 (ms) | 0.14 / 1.0 | 0.10 / 1.0 | 0.11 / 1.0 | |
| Connection hold mean / p99 (ms) | 1.95 / 7.96 | 1.97 / 7.60 | 2.13 / 8.30 | ≈ transaction duration |

### 6.7 Resource utilisation: database

| Metric | Run 1 | Run 2 | Run 3 |
|---|---|---|---|
| Container CPU avg / max (% of one CPU) | 1.6 / 6.3 | 1.5 / 7.0 | 1.5 / 6.1 |
| Statements executed (whole run incl. warm-up) | 6,324 | 6,346 | 6,322 |
| **Statements per HTTP request** | **1.79** | **1.79** | **1.79** |
| Commits / rollbacks / deadlocks | 5,536 / 0 / 0 | 5,182 / 0 / 0 | 5,274 / 0 / 0 |
| Buffer cache hit / blocks read from disk | 100% / 0 | 100% / 0 | 100% / 0 |
| Waiting locks (5 s samples, max) | 0 | 0 | 0 |

**Statements per endpoint (MEASURED, from `pg_stat_statements` call counts):**

| Endpoint | Statements |
|---|---|
| List | 2 (page + `count(*)`) |
| Detail | 1 |
| Book | 3 (`SELECT … FOR UPDATE`, `UPDATE event`, `INSERT booking`) |
| Lookup | 2 (booking + event summary) |

The mix-weighted expectation is 0.6·2 + 0.3·1 + 0.08·3 + 0.02·2 = **1.78**. Measured: 1.79.

**Slowest statement by mean time:** `INSERT booking` at 0.16–0.25 ms mean. Total database execution time was about 350–420 ms over roughly 14 minutes per run.

### 6.8 Run-to-run variation (3 runs)

| Metric | Min | Max | Spread |
|---|---|---|---|
| X (req/s) | 5.09 | 5.12 | 0.6% |
| Client p50 (ms) | 4.5 | 4.7 | 0.2 ms |
| Client p95 (ms) | 8.9 | 10.2 | 1.3 ms |
| Client p99 (ms) | 12.5 | 15.6 | 3.1 ms |
| Client max (ms) | 103.0 | 207.0 | 2× (driven by single events, see O4) |

**Reading:** p50 and p95 are stable enough to compare stages against. A later-stage change in p95 smaller than about 1.5 ms, or in p99 smaller than about 3 ms, is within the noise of this environment. **Max is not a stable metric here, and later stages should not be judged on it.**

## 7. Correctness verification

| Check | Result |
|---|---|
| `verify-invariants.sql` after each run: `tickets_booked ≤ capacity` and `tickets_booked = Σ quantity` for every event | **0 violations** in all 3 runs (about 300 bookings per run) |
| `BookingConcurrencyIT` (in `mvnw verify`): 20 × 1 ticket vs capacity 5 (×5), mixed quantities vs capacity 10 (×5), capacity reductions racing bookings | Pass |
| Test-sensitivity check: concurrency tests re-run with the row lock removed (local, never committed) | **All 11 fail.** 20 of 20 bookings succeed for capacity 5 through lost updates. The tests are capable of detecting the defect they guard against |
| Full test suite | 19 unit + 45 integration tests, all against PostgreSQL 18.6 (Testcontainers) |

## 8. Analysis and observations

**O1: the system is far from any limit at this load (MEASURED RESULT).** Every resource that could become a bottleneck is at or below a few percent of its capacity:
- CPU: about 2.5% of the app's CPUs and about 1.5% of PostgreSQL's.
- Connection pool: 0.1% in use.
- Threads: 10 of 200 Tomcat threads, no BLOCKED threads.
- Database: no lock waits, 100% cache hits.

So nothing at this load says anything about where the system *will* break. That's expected: Stage 1 is the reference point, not a capacity test.

**O2: the measurement pipeline is internally consistent (MEASURED RESULT).** Independent sources agree:
- k6 vs model: X within 2.4%.
- Server-side Little's Law vs X × R: 0.021 in both.
- Database vs mix: statements per request 1.79 measured, 1.78 expected.

That cross-checking is what makes later before/after comparisons trustworthy.

**O3: request cost is dominated by fixed overhead, not database work (MEASURED RESULT).**
- Database execution averages 0.03–0.25 ms per statement.
- Server-side median latency is about 3.6 ms.
- So most of each request's time is spent in the app's request path (Tomcat, security filter chain, Spring MVC, JSON serialisation, Hibernate) rather than in SQL.

HYPOTHESIS for later stages: the first thing to grow with load may be app CPU rather than database time. That's to be checked when load increases, not acted on now.

**O4: maximum latency tracks occasional long G1 pauses (MEASURED RESULT + HYPOTHESIS).**
- MEASURED: G1 young pauses of 130–194 ms occurred once or twice per run. Each evacuated about 290 MB, of which about 40 MB was live.
- MEASURED: runs 2 and 3 have client maxima of 166.7 and 207.0 ms, close to their longest pauses (155.8 and 193.7 ms). Run 1, whose longest pause was 42.5 ms, has a 103 ms maximum that this doesn't explain.
- HYPOTHESIS (**NOT VERIFIED**): young pauses this long for about 40 MB of survivors on 2 CPUs suggest environmental cost, such as first-touch of heap pages in the WSL2 VM (no `-XX:+AlwaysPreTouch`) or CPU contention on the host, rather than GC work itself. Request timestamps weren't recorded, so I can't prove a pause and a slow request coincided.
- **Impact:** at most a handful of requests per run (< 0.1%); p99 is unaffected.
- **Decision:** per the project rule (don't fix problems that don't exist), **no change is made.** Logged as an observation to re-check when load increases.

**O5: the listing endpoint's `count(*)` is the busiest statement by total time (MEASURED RESULT).** It accounts for about 30% of database execution time, at 0.05 ms per call over 180 upcoming events. It's harmless at this size; the assumption register (plan §16) records "Page responses run a COUNT" as scale-sensitive. Not acted on.

## 9. Comparison with previous stage
Not applicable: this is the first baseline. Future stages compare against §6, using the noise bands in §6.8.

## 10. Issues found
**None.** No real problem was observed, so no GitHub issue was opened (`03-development-workflow.md`).

Defects found and fixed during development were environment and harness issues, recorded in their commits and PRs:
- The JVM silently using SerialGC in the container.
- The host timezone ID rejected by PostgreSQL.
- Host port clashes.
- k6 VU reuse causing a burst at the start of steady state.
- The run script exiting silently under `set -e`.

## 11. Risks, limitations and threats to validity

| # | Limitation | Effect on conclusions |
|---|---|---|
| L1 | **Single shared laptop.** All containers share one host, separated by cpusets, but the hypervisor, memory bus and Windows background activity are shared | Absolute numbers are not production-representative. Comparisons are valid only on this setup |
| L2 | **Network latency ≈ 0** (Docker bridge) | Real client latency would add network round-trips. Server-side numbers are the more transferable ones |
| L3 | **Fully cached database** (17 MB, 100% hit, 0 disk reads) | Says nothing about I/O or cache-miss behaviour. That's deliberate for Stage 1 and studied when data grows |
| L4 | **Low load** (≈ 5 req/s) | Can't reveal contention, saturation or concurrency effects. Per-event lock contention is untested by design (plan §6.2) |
| L5 | **Synthetic workload** (mix, think time, quantities are ASSUMPTIONS) | Different real usage could change per-endpoint weights |
| L6 | **Max latency is unstable** (O4) | Use p95/p99 for comparisons |
| L7 | Host memory pressure (about 1 GB free) | Docker's VM crashed once during development from low memory. None of the measured runs were affected, but it's a risk for longer or heavier runs |

## 12. Recommendations and next steps

1. **Accept this report as the Stage 1 baseline.** Every acceptance criterion (AC1–AC12) is met; see the checklist below.
2. **Change nothing for performance.** No measured problem justifies a change.
3. **Carry the noise bands (§6.8) into Stage 2** as the threshold for calling any difference real.
4. **Stage 2 (multi-venue platform)**, per `01-evolution-proposal.md`:
   - Add venues, performers and price tiers to the listing and detail pages.
   - Generate a larger dataset (about 200 venues, 20K events, 1M bookings).
   - Re-run this scenario, then step the load up.
   - Watch statements per request on the listing. The baseline is **2 per list request**; growth with page size would be the evidence of N+1.
5. Before load grows (Stage 3 at the latest), run the Phase 0 calibration from `00` §G to find the load generator's and environment's ceilings.
6. Keep watching O4. If tail latency matters at higher load, investigate GC with JFR before changing any flag.

### Acceptance criteria checklist (`02-stage-1-plan.md` §13)

| AC | Criterion | Status | Evidence |
|---|---|---|---|
| AC1 | Builds | ✅ | `mvnw verify` green on every commit (intermediate commits checked in clean worktrees) |
| AC2 | Starts | ✅ | Health `UP` incl. `db` (local profile and container) |
| AC3 | Flyway on PostgreSQL | ✅ | V1–V2 applied to an empty PostgreSQL 18.6; "up to date" on restart; no "not tested" warning |
| AC4 | DB constraints | ✅ | `EventRepositoryIT`, `BookingRepositoryIT` |
| AC5 | Correct under concurrency | ✅ | `BookingConcurrencyIT` + 0 invariant violations after each run + sensitivity check |
| AC6 | Real PostgreSQL via Testcontainers | ✅ | 45 ITs on `postgres:18.6`; no in-memory DB on the classpath; ITs fail when Docker is unavailable (observed during development) |
| AC7 | Module boundaries | ✅ | `ModuleStructureTest` (3 modules, `verify()` passes) |
| AC8 | k6 reproducible | ✅ | 3 runs, identical procedure and commit; all validity checks pass; spreads in §6.8 |
| AC9 | Metrics usable | ✅ | Every metric of plan §12 present for each run |
| AC10 | Working state after each step | ✅ | Per-commit verification in each PR |
| AC11 | Nothing beyond Stage 1 | ✅ | No Grafana, Redis, Kafka, LB, second instance or payment code |
| AC12 | Documented | ✅ | This report; plan corrections recorded in `02` §6.1 |

## Appendix

### A. Raw results
- `results/stage-1/20261021T171647Z-2b919f8/` (run 1)
- `results/stage-1/20261021T173047Z-2b919f8/` (run 2)
- `results/stage-1/20261021T174428Z-2b919f8/` (run 3)

Each directory holds:
- `summary.md` / `summary.json`
- `k6-summary.json`
- `db-stats.txt`, `invariants.txt`
- `docker-stats.csv`, `pg-activity.csv`
- `environment.txt` (commit, image digests, JVM flags, analysis window)
- `app.log`
- `diagnostics/gc.log` (JFR recordings are kept locally and not committed)

### B. How to reproduce
```bash
cp .env.example .env            # set credentials/ports
loadtest/run-stage1.sh          # one full run (~15 min); repeat 3 times
```

### C. Metric definitions
| Metric | Definition |
|---|---|
| X | Server-side `http_server_requests` count increase (excluding actuator) over the trimmed steady window ÷ window length |
| Client latency | k6 `http_req_duration`, steady scenario |
| Server percentiles | `histogram_quantile` over Micrometer histogram buckets in the window |
| Little's Law values | Σ(time) ÷ window, from the timer sums: average requests in flight, average connections in use |
| GC | Parsed from `gc.log` within the window (authoritative); Micrometer's decaying maxima are not used for GC |
| Maxima of Hikari timers | Read from the window minus its first 120 s, because Micrometer `*_max` gauges decay over about 2 minutes |
| Statements per request | Sum of `pg_stat_statements.calls` (application statements) ÷ k6 total requests, both for the whole run including warm-up |
