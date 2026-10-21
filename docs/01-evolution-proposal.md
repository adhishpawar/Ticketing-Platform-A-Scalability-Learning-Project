# Evolution Proposal — An Evolving System, Not a Showcase (v0.1, DRAFT)

Status: **For review. No code, schema, project, Docker or load tests until approved.**
Date: 2026-10-07
Supersedes the *approach* in `00-investigation-design.md`. That doc had one app designed up front with six pre-planned hypotheses (H1–H6). Its environment constraints (§0), tool evaluation (§I), metric catalogue (§F) and risk list (§J) still apply and are referenced below rather than repeated.

Tags used: **FACT / ASSUMPTION / HYPOTHESIS / MEASURED RESULT / ROOT CAUSE / SOLUTION / NOT VERIFIED.**

---

## Step 1 — My understanding of the objective

We build a small product the way a team would. Each stage is implemented the **simplest way that's correct for that stage's requirements and load**. Then requirements, data and traffic change, and code that was correct under the old assumptions stops being correct or fast enough under the new ones. We notice that through measurement, prove the root cause, fix it at the lowest practical level, re-measure under the identical workload, and carry on building. The Git history records that real sequence.

### The honest tension, and how we handle it

We already know the six target problem classes. We can't un-know them. The rule that keeps the project honest:

> **Write each stage the way a competent developer would *for the requirements and load known at that moment*. Never write code worse than that to cause a problem. Never write code better than that to dodge one (no speculative optimization).**

That is how these problems arise in real systems. They aren't usually caused by bad code. They come from **assumption drift**:

| Code that was fine… | …until this changed |
|---|---|
| A listing that touches a relation per row | The page started showing more related data |
| A `@Transactional` service method | Someone added a remote call inside it |
| A check-then-write booking | Two buyers started arriving in the same millisecond |
| A `@Scheduled` job | A second instance was deployed |

Consequences we accept up front:

- **A problem may not appear when expected.** If it doesn't, we record that as a MEASURED RESULT and move on. We don't force it.
- **Problems may arrive coupled or in a different order.** For example, pool exhaustion (#1) may *be* the symptom of the transaction + external-API issue (#6).
- **Some fixes can prevent later problems.** For example, if the race-condition fix is an atomic SQL update, there may be nothing left for a distributed lock to protect. That's a legitimate engineering outcome, and the plan below doesn't depend on #5 coming from the same place as #4.

---

## Step 2 — Candidate domains

Scoring: **●** natural, **◐** possible but needs a push, **○** forced.

| Domain | #1 Pool | #2 N+1 | #3 Slow DB API | #4 Race / double | #5 Distributed | #6 Tx + ext API | Natural traffic spikes | Small start |
|---|---|---|---|---|---|---|---|---|
| **A. Event ticketing** | ● | ● | ● | ● | ● | ● | ● (on-sale moment) | ● |
| **B. University course registration** | ● | ● | ● | ● | ● | ◐ | ● (registration opens) | ● |
| C. E-commerce orders + inventory | ● | ● | ● | ● | ● | ● | ◐ (flash sales) | ◐ (scope creep) |
| D. Clinic / restaurant slot booking | ◐ | ● | ◐ | ● | ● | ● | ○ (traffic is flat) | ● |
| E. Digital wallet / ledger | ● | ◐ | ● | ● | ● | ● | ◐ | ○ (correctness rules dominate) |
| F. Coupon / promo redemption | ● | ○ | ◐ | ● | ◐ | ◐ | ● | ● (but too narrow to grow) |

### A. Event ticketing (a platform selling tickets for live events)

- **Initial system:** a venue publishes events with a fixed capacity. Customers browse upcoming events and book general-admission tickets. Payment happens at the door.
- **Natural growth:** more venues → performers, categories, price tiers → search and filtering → big on-sales → online payment → time-limited holds → availability requirements.
- **Where each problem fits:**
  - **N+1:** the listing shows venue, performers and tiers per event.
  - **Slow DB API:** search and "my bookings" over millions of rows.
  - **Race:** the last tickets of a popular show.
  - **Tx + external API:** card payment added inside the booking flow.
  - **Pool exhaustion:** on-sale concurrency × long transactions.
  - **Distributed:** hold-expiry and payment-reconciliation jobs once there are 2+ instances.
- **Why multiple instances become relevant:** an *availability* requirement. An on-sale can't be lost to one crash or one deploy. That reason isn't "add servers for speed", which fits your §9.
- **Load-testing realism:** excellent. The workload has a narrative: a quiet browsing baseline, then a sudden spike when a sale opens. You can't reason about that spike without separating users, requests per second and requests per user.

### B. University course registration

The strengths are much the same: a registration window opens at 09:00 (a natural spike), sections have seat limits (race conditions), and waitlist promotion is a scheduled job (distributed). The weakness is #6, because the external dependency (a student-information or payment system) feels bolted on. Its workload is also less familiar to most reviewers.

### C. E-commerce

It covers everything, but the domain *invites* building catalog, cart, inventory, shipping and so on up front, which is the opposite of what you asked for. Spikes need an invented "flash sale".

### D, E, F

- **D (slot booking):** has no natural high-concurrency moment, so scaling would feel artificial.
- **E (wallet / ledger):** domain-correctness rules (double-entry, regulation) would drown out the scalability learning.
- **F (coupons):** too narrow to grow through seven stages.

## Step 3 — Recommendation: A. Event ticketing

1. **The traffic increase is a business event, not an experimenter's dial.** "Tour announced, sale opens Friday 10:00" makes every load increase feel justified.
2. **All six problems have a *natural* trigger.** Each trigger is a requirement change rather than a code change made to cause a problem (see Step 4).
3. **It starts tiny:** 3 tables, about 5 endpoints.
4. **Correctness is easy to check.** "Tickets sold ≤ capacity" and "one payment per booking" are crisp invariants, so faster-but-wrong is detectable.
5. **External dependency, scheduler and second instance all appear for business reasons:** taking payments online, freeing unpaid holds, and surviving a crash during an on-sale.

Runner-up: **B** (course registration), if you'd prefer a domain other than commerce.

---

## Step 4 — Proposed evolution (conditional, not a script)

Each stage lists: the requirement, what we'd build, the workload, and **what *might* surface (HYPOTHESIS)**. Stages after a problem stage depend on what we actually find, so everything from Stage 3 on is provisional.

### Stage 1 — MVP: one venue sells tickets online

- **Requirement (ASSUMPTION; our fictional client):** "Our venue runs about 30 events a month. We want customers to see upcoming events and reserve tickets online instead of phoning. They pay at the door."
- **Build:**
  - Admin: create/update an event (name, start time, capacity, price).
  - Public: list upcoming events, view an event with remaining tickets, book N tickets (name, email), view a booking by reference.
- **Data:** `event`, `booking` (and a `customer` only if needed).
- **Quality bar:** validation, error handling, integration tests against real PostgreSQL.
- **Workload:** low (see Step 6).
- **Expected:** healthy. **Deliverable:** functional + technical baseline, plus the first smoke-level performance baseline.

### Stage 2 — Becomes a multi-venue platform

- **Requirement:** "Other venues want to use this." Add venues, performers (an event has many performers), categories and price tiers (standing / seated / VIP).
- **Build:** the listing and event pages now show venue, performers and tiers, with pagination.
- **Data growth:** about 200 venues, about 20K events (past and future), about 1M bookings (sized to be documented).
- **HYPOTHESIS:** the listing endpoint's query count grows with page size (**#2 N+1**).
- **Reproduction if it appears:** a page of 50 events; assert a bounded query count.

### Stage 3 — Search, filtering and history at scale

- **Requirement:** filter by city, date range and category. Sort by date or popularity. Customers see "my bookings" across years.
- **Data growth:** about 10M bookings, about 500K customers (ASSUMPTION; to be calibrated against the laptop's disk/RAM).
- **Traffic:** browsing traffic rises step by step.
- **HYPOTHESIS:** some filtered or sorted endpoints get slow because of the plan (sequential scan, sort, deep OFFSET, COUNT) (**#3 slow API due to DB**).
- **Evidence path:** `pg_stat_statements` → `EXPLAIN (ANALYZE, BUFFERS)`.

### Stage 4 — Big on-sales

- **Requirement:** a popular artist; 5,000 tickets sell out in minutes. Traffic becomes **spiky**: a ramp to the on-sale moment, then a booking burst.
- **Build:** nothing structurally new at first. The same booking code meets a new concurrency pattern. Customers double-click "Book" and clients retry on timeout.
- **HYPOTHESES:**
  - **#4:** overselling (check-then-write), plus duplicate bookings from retries.
  - Possibly **#1** if booking transactions become long or start to queue.
- **Reproduction:** an automated concurrent test, e.g. capacity = 1 with 20 parallel bookings → expect exactly 1 success.

### Stage 5 — Online card payment

- **Requirement:** "No more pay-at-door; customers must pay when booking." Integrate a **payment provider**. In the experiment it's a stub service with realistic, configurable latency and failure rate (ASSUMPTION; its latency profile is NOT VERIFIED against any real provider).
- **Build:** the natural first implementation calls the provider from the existing booking flow.
- **HYPOTHESIS:** under on-sale load, connections are held during the provider call. That causes pool waits (**#1**) whose root cause is the transaction boundary (**#6**). There are also failure modes: payment succeeded but the DB rolled back, or a timeout leaves the outcome unknown.

### Stage 6 — Ticket holds and background processing

- **Requirement:** "Hold tickets for 10 minutes while the customer pays; release unpaid holds. Reconcile payments the provider confirms late (webhook or poll)."
- **Build:** a hold state, an expiry job (`@Scheduled`) and a reconciliation job. On one instance this is fine.
- **Expected:** probably healthy on a single instance. If so, that is the MEASURED RESULT.

### Stage 7 — Two or more instances (an availability requirement)

- **Requirement:** "We lost an on-sale when the server restarted. Deploys and crashes must not take us down."
- **Build:** run 2 instances behind a load balancer. The LB enters **here**, for this reason.
- **HYPOTHESIS:** every instance runs the scheduled jobs, which leads to double release, double reconciliation and duplicate emails. Any JVM-local coordination (an in-memory dedupe, a `synchronized` section) stops protecting anything (**#5 distributed coordination**).
- **Solution space (to evaluate, not pre-chosen):**
  - a DB-backed lease or `ShedLock`
  - `SELECT … FOR UPDATE SKIP LOCKED` work claiming
  - PostgreSQL advisory locks
  - Redis, only if something requires it
- **Side effect to measure:** two instances × pool size changes the total connections PostgreSQL sees (FACT, PostgreSQL docs: `max_connections` defaults to 100).

### Stage 8 — Target workload

- **Requirement:** a headline on-sale at the target workload M (defined in user + RPS terms after Stage 4 calibration). Run the full journey (browse → hold → pay → confirm) at M; whatever breaks enters the same loop.
- **Final claim format:** "Under workload W, dataset D and hardware H, the system sustained X users / Y RPS with p95/p99/errors = …"

### Rules that apply at every stage

- A stage closes only when its baseline is recorded.
- We fix only measured problems, one controlled change at a time.
- Every problem gets an automated reproduction (a concurrency test, a query-count test or a load scenario) that stays in the repo as a regression test.

### The Git history this should produce (illustrative, not prescribed)

```
Initial Spring Boot project
Add event and booking domain
Add event listing and booking endpoints
Add validation and error handling
Add integration tests with PostgreSQL
Add Stage 1 baseline load test
Add venues and performers
Show performers and tiers on event listing
Add realistic multi-venue seed dataset
Investigate query count growth on event listing   ← only if it actually happens
…
```

---

## Step 5 — Stage 1 architecture (and nothing more)

```
k6 (only from end of Stage 1)  ──HTTP──►  Spring Boot app  ──JDBC──►  PostgreSQL
```

| Component | Why it's needed **now** |
|---|---|
| **Spring Boot**, single instance: Web MVC, Data JPA, Validation, Actuator | The app. Actuator/Micrometer provides metrics from day one, because we need a baseline |
| **PostgreSQL** | Real relational store. In-memory DBs would hide the locking and planner behaviour we'll need later |
| **Flyway** | The schema *will* evolve over 8 stages. Versioned migrations keep each stage's schema visible in Git history |
| **Testcontainers** (tests only) | Integration tests against real PostgreSQL. Needs the Docker engine, which is installed but currently stopped |
| **Java 21** | Already installed (FACT, environment probe). LTS |

Not in Stage 1, each with the requirement that would bring it in:

| Component | Arrives when |
|---|---|
| Load balancer | Stage 7 |
| Payment stub | Stage 5 |
| Scheduler | Stage 6 |
| Prometheus/Grafana | When a stage first needs time-series correlation, likely Stage 3 or 4. Before that, Actuator + k6 summaries are enough |
| Redis / Kafka | Only if a measured problem requires them |

Environment constraints from `00` §0 still apply: 4 cores / 7.7 GB shared by everything, CPU-pinned containers, and the Phase 0 calibration before trusting any load numbers.

## Step 6 — Stage 1 workload (all ASSUMPTIONS)

For a single venue with ~30 events/month, a busy day is a few thousand page views.

| Parameter | Value |
|---|---|
| Concurrent browsing users | 50 |
| Think time | exponential, mean 10 s |
| Request rate | ≈ 5 RPS |
| Mix | 60% list events, 30% view event, 8% book, 2% view booking |
| Payload | list ~20 events ≈ 3 KB, booking request ≈ 200 B |
| Dataset | 1 venue, ~360 events (a year), ~50K bookings |
| Run shape | 1 min ramp, 10 min steady, 1 min down |

This is deliberately small. The Stage 1 run only proves the measurement pipeline works and records a reference point.

The first **step-load** run (5 → 10 → 20 → 40 … RPS until the knee) belongs to the stage where traffic actually grows. The stages after it are derived from **measured** behaviour, not from a predetermined 100 → 1K → 75K ladder.

## Step 7 — How load testing enters development

1. **End of Stage 1:**
   - Add the load-test harness. k6 was evaluated in `00` §I; that recommendation still stands and awaits your approval.
   - Add one versioned scenario file mirroring the Stage 1 user journey.
   - Commit it as "Add baseline load test".
2. **Every stage after:**
   - The scenario evolves with the product (new endpoints and journeys).
   - The previous stage's scenario stays runnable, so regressions show up.
3. **Workload stages come from narrative + measurement:**
   - Stage 1–3: browsing traffic in steps.
   - Stage 4+: spike-shaped on-sale scenarios (arrival-rate model, so a slow server can't throttle the generator).
4. **Every discovered problem leaves behind two artifacts:**
   - A fast automated reproduction in the test suite (a query-count assertion, a concurrent-booking test, a connection-hold test).
   - A load-scenario before/after comparison under identical conditions.
5. **Lightweight stage record:** `docs/stages/NN-name.md`, using your §22 template. Full investigation write-ups only for real problems.
6. **Run validity:**
   - Same dataset snapshot, warm-up and CPU pinning.
   - k6's `dropped_iterations` must be 0.
   - Baseline repeated to measure noise.

---

## Decisions for you

| # | Decision | My recommendation |
|---|---|---|
| E1 | Domain | **A. Event ticketing** (B as fallback) |
| E2 | Stage 1 scope as described | Approve |
| E3 | Stage 1 workload assumptions | Approve as a starting point |
| E4 | Stage 1 stack | Java 21, Spring Boot (current stable), PostgreSQL, Flyway, Testcontainers. Build tool: Maven or Gradle? |
| E5 | k6 as load tool (from `00` §I) | Approve, or choose Gatling for a Java DSL |
| E6 | Git | `git init` this folder at Stage 1 start; commit per real step; never squash |

**STOP: awaiting approval.**
