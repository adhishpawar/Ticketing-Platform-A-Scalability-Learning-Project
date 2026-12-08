# Ticketing Platform — A Scalability Learning Project

A Java 21 + Spring Boot backend that **grows the way real products do**. Problems are allowed to emerge from changing requirements, data and traffic. None are planted. Each one is then measured, investigated and fixed with evidence.

> **Status:** Stage 1 is complete. The healthy baseline was measured on 2026-10-21; see the [Stage 1 performance report](docs/stages/01-baseline.md). **Stage 2 (multi-venue platform) is complete** (2026-11-10): one real problem was measured and fixed (N+1 on the list endpoints, issue #9, 102 → 4 statements per page); see the [Stage 2 performance report](docs/stages/02-multi-venue.md). Stage 3 (search, filtering and history at scale) is in progress.

---

## Problem statement

Most scalability tutorials start with broken code and show the fix. Real systems don't fail that way. Code that was correct under yesterday's assumptions stops being correct or fast enough when:

- the product gains features, or
- data volume grows, or
- concurrency rises, or
- an external dependency is added, or
- a second instance is deployed.

This project simulates that process for an **event-ticketing platform**. The goal is to be able to explain, with measurements:

> "Here was the original system. At this load, this subsystem became the bottleneck. Here is the evidence, the root cause, the options considered and the fix. After fixing it, the bottleneck moved here…"

Problem classes we expect to meet *if and when the system naturally produces them*:

1. DB connection pool exhaustion
2. N+1 queries
3. Slow API due to the database
4. Race conditions and double processing
5. Distributed coordination across multiple instances
6. Transactions spanning external API calls

**Rules:**

- No problem is manufactured.
- No optimisation is made before a problem is measured.
- One change at a time, re-run under the identical workload.
- Results are claimed only for the defined workload, dataset and hardware.

## Evolution roadmap

Every stage after Stage 1 is provisional. See `docs/01-evolution-proposal.md`.

| Stage | Requirement | What *might* surface (hypothesis) |
|---|---|---|
| **1** | **One venue publishes events; customers book tickets and pay at the door** | **Nothing. This is the healthy baseline** |
| **2** | **Multi-venue platform: venues, performers, price tiers** | **N+1 queries: measured and fixed (#9)** |
| 3 | Search, filters, booking history at scale | Slow queries |
| 4 | Big on-sales: booking bursts and retries | Lock contention, duplicate submissions |
| 5 | Online card payment | Transaction held across the external call |
| 6 | Ticket holds with expiry jobs | Probably healthy on one instance |
| 7 | Two or more instances (availability) | Scheduled jobs running twice |
| 8 | Target-scale on-sale | Whatever breaks next |

---

## Stage 1: Healthy baseline

### Requirement

*"Our venue runs about 30 events a month. We want customers to see upcoming events and reserve tickets online instead of phoning. They pay at the door."*

### Scope

- **Admin:** create and update events (name, start time, capacity, price).
- **Public:** list upcoming events, view an event and its remaining tickets, book 1–10 tickets (name and email), view a booking by its reference.
- **Correctness from day one:** tickets sold can never exceed capacity, even under concurrent requests. Booking locks the event's row (`SELECT … FOR UPDATE`). The invariant `tickets_booked = Σ quantity` is verified by concurrency tests and after every load run.

### Architecture

A single **modular monolith**: one JVM and one PostgreSQL database.

```
k6 (load tests) ──► Spring Boot app ──► PostgreSQL
                     ├── event     (events, capacity, ticket inventory)
                     ├── booking   (bookings, references)
                     └── shared    (money, errors, config)
```

### APIs

| Method | Path | Purpose |
|---|---|---|
| GET | `/api/events` | Upcoming events (paged) |
| GET | `/api/events/{id}` | Event detail and tickets available |
| POST | `/api/events/{id}/bookings` | Book tickets (pay at door) |
| GET | `/api/bookings/{reference}` | View a booking |
| POST | `/api/admin/events` | Create event (admin) |
| PUT | `/api/admin/events/{id}` | Update event (admin) |

## Stage 2: Multi-venue platform

### Requirement

*"Other venues want to sell tickets through us. Customers should see where an event is, who is performing, and the ticket types (standing, seated, VIP) with their prices. Each venue wants a page listing its upcoming events."*

### Scope

- **Venues** (name, city), **performers**, and **price tiers** per event (1–5, each with its own price and capacity, one currency per event). An event has 1–10 performers in billing order.
- **Listing** shows venue, city, performers, the lowest ("from") price and tickets available; **event detail** adds the tiers.
- **Booking** is per tier. Inventory is locked per tier row, so tiers of one event don't wait for each other.
- Stage 1 data is migrated: one "Original venue" and one "General admission" tier per event (migrations V3–V5).

### APIs (changes from Stage 1)

| Method | Path | Change |
|---|---|---|
| GET | `/api/events`, `/api/events/{id}` | Add `venue`, `performers`, `priceFrom`; detail adds `tiers`. The top-level `capacity` and `ticketPrice` are gone (they live on tiers) |
| GET | `/api/venues` | New: venue list |
| GET | `/api/venues/{id}/events` | New: a venue's upcoming events |
| POST | `/api/events/{id}/bookings` | **Breaking:** body requires `tierId`; unknown tier is `404 TIER_NOT_FOUND` |
| GET | `/api/bookings/{reference}` | Adds `tier` |
| POST | `/api/admin/venues`, `/api/admin/performers` | New |
| POST / PUT | `/api/admin/events[/{id}]` | Take `venueId`, `performerIds[]` (bill order) and `tiers[{id?, name, price, capacity}]`; on update a tier without an `id` is added, an omitted tier is removed only if nothing was sold from it |

This is a breaking API change; the project is pre-1.0 with no external clients, so there is no versioning (decision S2-D3). Plan: [docs/05-stage-2-plan.md](docs/05-stage-2-plan.md).

```bash
# venue, performer, then an event with two tiers (admin)
curl -u admin:$ADMIN_PASSWORD -H 'Content-Type: application/json' -d '{"name":"Blue Hall","city":"Leeds"}' localhost:8080/api/admin/venues
curl -u admin:$ADMIN_PASSWORD -H 'Content-Type: application/json' -d '{"name":"The Band"}' localhost:8080/api/admin/performers
curl -u admin:$ADMIN_PASSWORD -H 'Content-Type: application/json'   -d '{"name":"Jazz night","startsAt":"2027-01-15T20:00:00Z","venueId":1,"performerIds":[1],"tiers":[{"name":"Standing","price":{"amount":"18.00","currency":"EUR"},"capacity":200},{"name":"VIP","price":{"amount":"60.00","currency":"EUR"},"capacity":20}]}'   localhost:8080/api/admin/events
# book a tier (public)
curl -H 'Content-Type: application/json' -d '{"tierId":1,"customerName":"Ada","customerEmail":"ada@example.com","quantity":2}'   localhost:8080/api/events/1/bookings
```

## Stage 3: Search, filtering and history (in progress)

### Requirement

*"Customers want to find events by city, date and category, and sort them by date or by popularity. Customers who book often want to see all their bookings, across the years, in one place."*

### Scope

- **Customers** have accounts (email and password, HTTP Basic). Bookings belong to a customer; the booking keeps the name and email as they were at booking time.
- **Categories**: one per event.
- **Search** upcoming events by city, date range and category, sorted by date or by popularity (tickets sold in the last 30 days), with stable paging.
- **History**: a customer's own bookings, newest first.
- Earlier data is migrated (V6–V8): existing events get a "General" category; one customer is created per distinct booking email, without a password. These accounts cannot sign in yet: registering with such an email returns 409 until email verification exists.

### APIs (changes from Stage 2)

| Method | Path | Change |
|---|---|---|
| POST | `/api/customers` | New: register (name, email, password of at least 12 characters and at most 72 bytes) |
| GET | `/api/bookings/{reference}` | **Breaking:** requires sign-in; only the customer who made the booking can see it (others get 404) |
| GET | `/api/events/search?city&from&to&category&sort=date\|popularity&page&size` | New: search upcoming events (city ignores case; dates are UTC days, inclusive) |
| GET | `/api/me/bookings?page&size` | New: the signed-in customer's bookings, newest first |
| POST | `/api/events/{id}/bookings` | **Breaking:** requires a signed-in customer; the body is now `{tierId, quantity}` |
| GET | `/api/events`, `/api/events/{id}`, `/api/venues/{id}/events` | Add `category` |
| POST | `/api/admin/categories` | New |
| POST / PUT | `/api/admin/events[/{id}]` | Require `categoryId` |

This is a breaking API change (decision S3-D7); the project is pre-1.0 with no external clients. Plan: [docs/06-stage-3-plan.md](docs/06-stage-3-plan.md).

### Tech stack

The versions were checked on 2026-10-21; `docs/02-stage-1-plan.md` §0.2 records the sources.

| Area | Choice |
|---|---|
| Language and framework | Java 21, Spring Boot 4.1.1 (Spring Framework 7.0.9) |
| Persistence | Spring Data JPA, Hibernate 7.4, HikariCP 7.0, PostgreSQL 18.6, Flyway 12.4 |
| Testing | JUnit 6, Testcontainers 2.0 (real PostgreSQL, no H2), Spring Modulith 2.1 boundary checks |
| Observability | Spring Boot Actuator, Micrometer, Prometheus 3.13 LTS (during load runs only) |
| Load testing | k6 2.3.0 |

### Baseline workload

All of these are assumptions, not capacity claims:

- 50 virtual users, each sending a request and then thinking for an average of 10 s, which predicts about 5 requests/s.
- Request mix: 60% list events, 30% view an event, 8% book, 2% view a booking.
- Dataset: about a year of operation, roughly 360 events and 46K bookings.
- Each run: 2-minute warm-up, then 10 minutes of steady load, repeated 3 times.

### Baseline result (MEASURED, 3 runs; [full report](docs/stages/01-baseline.md))

| Throughput | Client p50 | Client p95 | Client p99 | Errors | Invariant violations | App CPU | Pool in use |
|---|---|---|---|---|---|---|---|
| 5.09–5.12 req/s (model: 5.00) | 4.5–4.7 ms | 8.9–10.2 ms | 12.5–15.6 ms | 0 | 0 | ≈ 2.5 % | ≈ 0.1 % |

These numbers hold only for this workload, dataset and laptop (see the report's §11). They are a reference point, not a capacity claim.

### Not in Stage 1

Payments, ticket holds, customer accounts, caching, Redis, Kafka, a load balancer, multiple instances and performance tuning. Each arrives only when a requirement or a measured problem needs it.

---

## Running it

Prerequisites: JDK 21, Docker Desktop, Git Bash (on Windows). On Windows, make sure `JAVA_HOME` points to JDK 21.

```bash
cp .env.example .env        # then set passwords; change host ports if they clash locally
docker compose up -d postgres
./mvnw spring-boot:run -Dspring-boot.run.profiles=local
```

- API: `http://localhost:${SERVER_PORT}`. Operational endpoints: `http://localhost:${MANAGEMENT_PORT}/actuator/health`.
- Admin endpoints use HTTP Basic with `ADMIN_USERNAME` / `ADMIN_PASSWORD` from `.env`. Customers sign in with HTTP Basic using the email and password they registered.

```bash
# admin: a venue, a category, a performer, then an event with two tiers
curl -u admin:$ADMIN_PASSWORD -H 'Content-Type: application/json' -d '{"name":"Blue Hall","city":"Leeds"}' localhost:8080/api/admin/venues
curl -u admin:$ADMIN_PASSWORD -H 'Content-Type: application/json' -d '{"name":"Concerts"}' localhost:8080/api/admin/categories
curl -u admin:$ADMIN_PASSWORD -H 'Content-Type: application/json' -d '{"name":"The Band"}' localhost:8080/api/admin/performers
curl -u admin:$ADMIN_PASSWORD -H 'Content-Type: application/json'   -d '{"name":"Jazz night","startsAt":"2027-01-15T20:00:00Z","venueId":1,"categoryId":1,"performerIds":[1],"tiers":[{"name":"Standing","price":{"amount":"18.00","currency":"EUR"},"capacity":200},{"name":"VIP","price":{"amount":"60.00","currency":"EUR"},"capacity":20}]}'   localhost:8080/api/admin/events
# customer: register, search, book a tier, see the history
curl -H 'Content-Type: application/json' -d '{"name":"Ada","email":"ada@example.com","password":"a-long-enough-password"}' localhost:8080/api/customers
curl 'localhost:8080/api/events/search?city=Leeds&sort=popularity'
curl -u ada@example.com:a-long-enough-password -H 'Content-Type: application/json' -d '{"tierId":1,"quantity":2}' localhost:8080/api/events/1/bookings
curl -u ada@example.com:a-long-enough-password localhost:8080/api/me/bookings
```

### Tests

```bash
./mvnw verify    # *Test: unit + module boundaries (no Docker); *IT: PostgreSQL 18.6 via Testcontainers
```

### Load test (Stage 1 baseline)

```bash
loadtest/run-stage1.sh           # full run: 2 min warm-up + 10 min steady, ~15 min
loadtest/run-stage1.sh --smoke   # 2-minute harness check (numbers are not a baseline)
```

Each run writes `results/stage-1/<timestamp>-<commit>/`. That includes `summary.md`, the k6 summary, Prometheus-derived metrics, PostgreSQL statement statistics, the GC log, container samples and the invariant check.


## Repository layout

```
├── src/main/java/com/ticketing/
│   ├── event/        event module: root package = public contract (TicketInventory, EventCatalog, …)
│   │   ├── api/  application/  domain/  infrastructure/   (internal)
│   ├── booking/      booking module (api / application / domain / infrastructure)
│   └── shared/       Money, PageResponse, ApiException, problem+json handler, security, clock
├── src/main/resources/db/migration/   Flyway: V1 event, V2 booking
├── src/test/java/…    *Test = unit + module boundaries · *IT = PostgreSQL via Testcontainers
├── loadtest/
│   ├── k6/stage1-baseline.js          workload model
│   ├── data/                          reset, deterministic seed, invariant check (not Flyway)
│   ├── sql/db-stats.sql               pg_stat_* collection
│   ├── prometheus/prometheus.yml
│   ├── run-stage1.sh                  one reproducible run
│   └── summarize.py                   run summary + validity checks
├── results/stage-1/<run>/             raw evidence for every baseline run
├── compose.yaml · Dockerfile          PostgreSQL; load-test profile (app, Prometheus, k6)
└── docs/                              design, plans, workflow, stage reports, report template
```

## Documentation

| Doc | Contents |
|---|---|
| `docs/00-investigation-design.md` | Hardware limits, metrics, tooling, risks |
| `docs/01-evolution-proposal.md` | Domain choice and stage-by-stage evolution |
| `docs/02-stage-1-plan.md` | Stage 1 design, acceptance criteria, commit plan |
| `docs/03-development-workflow.md` | Branches, issues, PRs, stage lifecycle |
| `docs/stages/01-baseline.md` | Stage 1 performance & evaluation report |
| `docs/templates/performance-report.md` | Report template used by every stage |
| `docs/04-roadMap.md` | End-to-end roadmap with flowcharts |
