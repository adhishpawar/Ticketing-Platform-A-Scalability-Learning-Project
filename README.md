# Ticketing Platform — A Scalability Learning Project

A Java 21 + Spring Boot backend that **grows the way real products do**. Problems are allowed to emerge from changing requirements, data and traffic. None are planted. Each one is then measured, investigated and fixed with evidence.

> **Status:** Stage 1 is planned (`docs/02-stage-1-plan.md`) and implementation hasn't started.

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
| 2 | Multi-venue platform: venues, performers, price tiers | N+1 queries |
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
- **Correctness from day one:** tickets sold can never exceed capacity, even under concurrent requests. Booking locks the event's row, and a database `CHECK` constraint is the backstop.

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

### Not in Stage 1

Payments, ticket holds, customer accounts, caching, Redis, Kafka, a load balancer, multiple instances and performance tuning. Each arrives only when a requirement or a measured problem needs it.

---

## Documentation

| Doc | Contents |
|---|---|
| `docs/00-investigation-design.md` | Hardware limits, metrics, tooling, risks |
| `docs/01-evolution-proposal.md` | Domain choice and stage-by-stage evolution |
| `docs/02-stage-1-plan.md` | Stage 1 design, acceptance criteria, commit plan |
| `docs/03-development-workflow.md` | Branches, issues, PRs, stage lifecycle |
| `docs/04-roadMap.md` | End-to-end roadmap with flowcharts |
