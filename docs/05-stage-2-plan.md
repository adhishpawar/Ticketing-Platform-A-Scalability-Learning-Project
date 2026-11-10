# Stage 2 Plan — Multi-venue Platform

Status: **Completed 2026-11-10.** Decisions S2-D1 to S2-D6 approved; results in `stages/02-multi-venue.md` (PER-S2-001).
Date: 2026-10-22
Source of truth for evolution: `01-evolution-proposal.md` → Stage 2.
Baseline to compare against: `stages/01-baseline.md`.
Workflow: `03-development-workflow.md`. Report format: `templates/performance-report.md`.

Tags: **FACT / ASSUMPTION / HYPOTHESIS / PREDICTION / MEASURED RESULT / NOT VERIFIED.**

---

## 1. Requirement (ASSUMPTION: our fictional client)

> "Other venues want to sell tickets through us. Customers should see **where** an event is, **who** is performing, and the **ticket types** (standing, seated, VIP) with their prices. Each venue wants a page listing its upcoming events."

| Stage 1 | Stage 2 |
|---|---|
| One implicit venue | Many venues (name, city) |
| Event has one price and one capacity | Event has **price tiers**, each with its own price and capacity |
| No performers | An event has 1+ **performers** (billing order) |
| Listing shows name, date, price, availability | Listing shows venue, city, performers, "from" price, availability |
| Book N tickets for an event | Book N tickets **of a tier** |

## 2. What changes, and what stays the same

- **Stays the same:**
  - modular monolith, one JVM, PostgreSQL 18.6
  - pay at the door, no customer accounts
  - booking correctness rule: lock → check → update → insert → commit
  - Hikari/Tomcat/JVM configuration
  - k6 closed model
  - the run procedure
- **New domain data** lives in the existing **`event` module**: venue, performer and price tier are all part of the event catalogue. A new module would only add cross-module plumbing with no requirement behind it.
- **Booking** now references a tier, and the inventory lock moves from the event row to the **tier row**. Capacity is per tier, so the lock goes where the invariant lives.

### 2.1 How the code will be written: the honest part (decision S2-D1)

We know this stage is where N+1 *may* appear (`01` Stage 2 hypothesis). The same rule as Stage 1 applies: **write it the way a competent developer would for the current requirement, neither worse nor better.**

| Choice | What we'll do | Why it's the competent default |
|---|---|---|
| Associations | `Event @ManyToOne(fetch = LAZY) Venue`; `Event @OneToMany PriceTier`; `Event` ↔ `Performer` through an `event_performer` join entity (billing order) | Standard JPA modelling; `LAZY` on `@ManyToOne` is widely recommended (JPA's default is EAGER, FACT: JPA spec) |
| Listing query | The existing paged repository query, then map entities to DTOs inside the read-only transaction | Exactly how Stage 1 already works; the new fields are added to the same mapping |
| Fetch tuning (fetch joins, `@EntityGraph`, batch size, projections) | **Not done up front** | That would be optimising before a problem is measured, which the project rules forbid |

**PREDICTION** (from how lazy associations behave): mapping a page of *k* events will load the venue, tiers and performers per event, giving roughly 1 + 1 (count) + about 3k statements per list request. For k = 20 that's around 60 statements, against 2 in Stage 1.

That's stated **before** writing the code, so the measurement can confirm or refute it. If it is confirmed **and** it measurably degrades the system under load, it enters the investigation loop and gets a GitHub issue. If it's confirmed but harmless at Stage 2 load, that's recorded as a MEASURED RESULT and left alone.

## 3. Domain model (Stage 2)

```
Venue (new)                 Performer (new)              PriceTier (new)
id, name, city,             id, name, createdAt          id, event_id, name,
createdAt                                                price: Money, capacity,
                                                         tickets_booked, sortOrder
Event (changed)                                          invariant: 0 ≤ booked ≤ capacity
id, venue_id → Venue, name, description, startsAt
tiers: List<PriceTier>      performers: List<EventPerformer(performer, billingOrder)>
(capacity / price / tickets_booked move from Event to PriceTier)

Booking (changed)
… + price_tier_id → PriceTier          (event_id kept for lookup and integrity)
```

Rules:
- Booking locks the **tier** row: `SELECT … FROM price_tier WHERE id = ? AND event_id = ? FOR UPDATE`.
- Unit price = the tier price at the time of booking (the snapshot, as before).
- An event must have 1–5 tiers and 1–10 performers (ASSUMPTION; app policy).
- Tier capacity can't drop below that tier's tickets booked.

## 4. Database migrations

| Migration | Content |
|---|---|
| `V3__add_venues_and_performers.sql` | `venue`, `performer`, `event_performer (event_id, performer_id, billing_order, PK(event_id, performer_id))`; `event.venue_id` (FK, NOT NULL after backfill) |
| `V4__add_price_tiers.sql` | `price_tier` with CHECKs (`capacity > 0`, `0 ≤ tickets_booked ≤ capacity`, price ≥ 0); `booking.price_tier_id` (FK, NOT NULL after backfill) |
| `V5__move_capacity_to_tiers.sql` | Backfill (below), then drop `event.capacity`, `event.tickets_booked`, `event.ticket_price_*` |

**Backfill (keeps every Stage 1 row valid):**
1. Create one venue, "Original venue".
2. Give every existing event one tier, "General admission", with the event's capacity, price and `tickets_booked`.
3. Set every booking's `price_tier_id` to that tier.
4. The invariant `tier.tickets_booked = Σ booking.quantity` holds after migration, and that's tested.

**Indexes, each justified by a new access pattern:**

| Index | Access pattern |
|---|---|
| `event (venue_id, starts_at)` | The venue page: upcoming events of one venue, by date |
| `price_tier (event_id)` | Load an event's tiers |
| `event_performer` primary key `(event_id, performer_id)` | Load an event's performers |
| `event_performer (performer_id)` | **Not added**: no Stage 2 query goes from performer to events |
| `booking (event_id)` | **Still not added**: no query reads bookings by event (Stage 1 assumption register) |

## 5. API changes

| Endpoint | Change |
|---|---|
| `GET /api/events?page&size` | Each item adds `venue {id, name, city}`, `performers [names in billing order]`, `priceFrom`, and `ticketsAvailable` (sum over tiers) |
| `GET /api/events/{id}` | Adds venue, performers and `tiers [{id, name, price, ticketsAvailable}]` |
| **new** `GET /api/venues?page&size` | Venue list |
| **new** `GET /api/venues/{id}/events?page&size` | A venue's upcoming events (same item shape as the listing) |
| `POST /api/events/{id}/bookings` | Body adds a **required** `tierId`; 404 `TIER_NOT_FOUND` if the tier doesn't belong to the event; 409 `TICKETS_UNAVAILABLE` per tier |
| `GET /api/bookings/{reference}` | Adds `tier {id, name}` |
| **new** `POST /api/admin/venues`, `POST /api/admin/performers` | Admin creation |
| `POST /api/admin/events` | Takes `venueId`, `performerIds[]` (ordered), `tiers[{name, price, capacity}]` |
| `PUT /api/admin/events/{id}` | Same shape; tiers matched by id; a tier's capacity can't drop below its booked count |

**Breaking change.** The booking request now requires `tierId`. This is pre-1.0 with no external clients, so there's no versioning; that's noted in the README.

## 6. Dataset

| Dataset | Content | Purpose |
|---|---|---|
| **A: Stage 1 shape, migrated** | `seed-stage1.sql` run against V1–V2, then migrated by V3–V5. Result: 1 venue, 360 events × 1 tier, 46,630 bookings | Isolates **code** changes from data changes |
| **B: Stage 2 platform** (`seed-stage2.sql`, deterministic) | See below | Stage 2 realism |

Dataset B (ASSUMPTIONS):

| Item | Value |
|---|---|
| Venues | **200** across 25 cities |
| Performers | **5,000** |
| Events | **20,000**: 100 per venue, half past and half upcoming over ±6 months |
| Tiers | **1–3 per event** (cycling), about 40K |
| Performers per event | **1–4 per event** (cycling), about 50K links |
| Bookings | About **1,000,000** (past events about 85% full, upcoming 70% → 5%) |

PREDICTION for dataset B: about 250–350 MB including indexes. That's **larger than `shared_buffers` (128 MB, FACT: PG default)** but smaller than the PostgreSQL container's 1 GB, so it will be partly served from the OS cache. That's a realistic change from Stage 1's "everything in shared buffers". The seed time and size are measured and recorded (NOT VERIFIED).

The dataset never touches Flyway; it's seeded after migrations, as in Stage 1.

## 7. Testing flow

### 7.1 Functional tests (must stay green on every commit)

| Layer | New / changed |
|---|---|
| Unit | `PriceTier` invariants; `Event` tier and performer policy; DTO "from price" and availability sums |
| Repository IT | New constraints (tier CHECKs, FKs, join-table PK); **migration test**: Stage 1 data seeded on V2, migrate to V5, assert the invariants and the backfill |
| API IT | New fields; venue endpoints; tier booking (`TIER_NOT_FOUND`, per-tier sold out); admin create/update with tiers and performers |
| Concurrency IT | Existing races, now on a tier, plus **two tiers of the same event booked concurrently, each staying ≤ its own capacity** |
| Architecture | Modulith `verify()` (still 3 modules) |

### 7.2 Performance testing flow

```mermaid
flowchart TD
    C[Phase 0 calibration<br/>k6 vs /actuator/health:<br/>find generator and environment ceiling] --> A1
    A1[Run A1: Stage 1 workload<br/>new code + dataset A<br/>3 runs] -->|compare with Stage 1 baseline| A2
    A2[Run A2: Stage 2 workload<br/>new code + dataset B<br/>3 runs = Stage 2 baseline] --> S
    S[Step load: 50 to 100 to 200 to 400 to 800 VUs ...<br/>1 run per step, 1 min warm-up + 5 min steady] --> K{Knee found?<br/>see 7.4}
    K -- no, environment ceiling reached --> R[Report: no knee below the ceiling]
    K -- yes --> I[Investigation loop<br/>diagnostic run at the knee:<br/>statement counts, JFR, pg_stat_statements]
    I --> P{Real problem<br/>with evidence?}
    P -- yes --> G[GitHub issue, then a fix PR with ONE change,<br/>then re-run the SAME step]
    P -- no --> R
    G --> S
```

| Run | Purpose | Code | Data | Workload | Repeats |
|---|---|---|---|---|---|
| **P0** | Generator and environment ceiling (`00` §G) | — | — | k6 → `GET /actuator/health`, step VUs with no think time | 1 |
| **A1** | Effect of the **code** change alone | Stage 2 | A | **Stage 1 scenario** (adapted only to send `tierId`) | 3 |
| **A2** | Stage 2 baseline | Stage 2 | B | Stage 2 scenario (§7.3) at 50 VUs | 3 |
| **S1…Sn** | Find the knee | Stage 2 | B | Stage 2 scenario at 100, 200, 400, 800 … VUs | 1 each (3 at the knee) |
| **D** | Diagnosis at the knee only | Stage 2 + `diagnostics` profile | B | Same as the knee step | 1 |

**Why A1 and A2 are separate:** Stage 2 changes both code *and* data. A1 holds the data shape constant, so any difference from the Stage 1 baseline is attributable to the code. A2 then adds the data growth. One change at a time.

### 7.3 Stage 2 workload (ASSUMPTIONS)

| Parameter | Value |
|---|---|
| Users / think time | 50 VUs at A2; stepped in S1…Sn; think ~Exp(10 s) |
| Mix | list events 45% · venue page 15% · view event 30% · book 8% (random tier of the event; quantity 1–4 as before) · view booking 2% |
| Event selection | Uniform over upcoming events (popularity skew is Stage 4) |
| Run shape | A1/A2: 2 min warm-up + 10 min steady (same as Stage 1). Steps: 1 min warm-up + 5 min steady |
| Predicted X | N ÷ (Z + R): about 5 req/s at 50 VUs; about 80 req/s at 800 VUs if R stays small |

### 7.4 Knee criteria (decided before measuring)

A step counts as "degraded" when any of these hold:

| Signal | Threshold | Basis |
|---|---|---|
| Throughput | Measured X < 90% of N ÷ (Z + R_measured) | The closed-model law stops holding, so the system is queueing |
| p95 latency | More than 2× the A2 baseline **and** above the Stage 1 noise band (+1.5 ms) | Disproportionate growth |
| Saturation | Hikari `pending` > 0 sustained; Tomcat busy > 80% of max; app or DB container CPU > 80% of its cpuset | Resource exhausted |
| Errors | Any 5xx or timeouts | — |
| Validity | k6 CPU > 70% of its CPUs | The run is invalid and the environment is the limit, so stop stepping |

These are **detection criteria**, not success targets. Stage 2's success criterion is functional correctness plus a measured, explained baseline (§9).

### 7.5 Diagnostics, used only in run D, never in measurement runs

- `diagnostics` Spring profile, enabled at runtime with `--spring.profiles.active=diagnostics`:
  - `hibernate.generate_statistics=true` plus per-request statement counts in the log
  - `org.hibernate.SQL` at DEBUG for a short window
- JFR with the `profile` settings instead of `default`.
- `pg_stat_statements` per statement shape (already collected every run).
- **Statements per request by endpoint** comes from every run (`pg_stat_statements` calls ÷ requests per endpoint). It is the primary N+1 evidence and needs no diagnostics profile.

## 8. Configuration

| Item | Stage 2 setting | Change from Stage 1? |
|---|---|---|
| HikariCP pool | 10 (default) | No |
| Tomcat threads | 200 (default) | No |
| JVM | `-Xms512m -Xmx512m -XX:+UseG1GC`, UTC, GC log, default JFR | No |
| Open Session in View | off | No |
| Hibernate fetch settings (`default_batch_fetch_size`, etc.) | **Not set** (§2.1) | No |
| Container cpusets / memory | k6 0–1 · app 2–3 · PG 4–5 · Prometheus 6; app 1 GB, PG 1 GB | No. k6 memory may need raising for ≥ 400 VUs, decided by P0 and recorded |
| New: `application-diagnostics.yml` | Hibernate statistics + SQL logging | Diagnostic runs only |
| Harness | `run-stage1.sh` is generalised into `loadtest/run.sh --scenario stage1\|stage2 --dataset A\|B --vus N --steady S [--diagnostics]`; summariser unchanged apart from per-endpoint statements | Behaviour of Stage 1 runs unchanged (verified by re-running one) |
| k6 | `loadtest/k6/stage2.js`; `stage1-baseline.js` kept and adapted only for `tierId` | — |

## 9. Acceptance criteria (Stage 2)

| # | Criterion | Verification |
|---|---|---|
| S2-AC1 | Build green; all Stage 1 tests still pass (adapted for tiers) | `mvnw verify` |
| S2-AC2 | Migrations V3–V5 apply to an empty DB **and** to a DB holding Stage 1 data, with invariants preserved | Migration IT + dataset A load |
| S2-AC3 | New constraints enforced by PostgreSQL | Repository ITs |
| S2-AC4 | Per-tier inventory correct under concurrency (incl. 2 tiers in parallel) | Concurrency ITs + `verify-invariants.sql` (now per tier) after every run |
| S2-AC5 | Module boundaries still pass | Modulith test |
| S2-AC6 | P0 ceiling measured and recorded | P0 run |
| S2-AC7 | A1 and A2 baselines: 3 valid runs each | Run validity checks |
| S2-AC8 | Load stepped until a knee or the environment ceiling | S-runs table |
| S2-AC9 | Statements per request per endpoint measured and compared with the §2.1 prediction | Run summaries |
| S2-AC10 | Any real problem: issue → evidence → one-change fix → re-run of the same step, with before/after | Issue + PR, if applicable |
| S2-AC11 | Report `stages/02-multi-venue.md` in the template format | The document |

## 10. Planned PRs (stage plan, per `planned-prs` workflow)

| PR | Content |
|---|---|
| **S2 · 1/3 Multi-venue domain** | V3–V5 migrations + backfill, venue/performer/tier model, API changes, tests (unit, repository, migration, API, concurrency) |
| **S2 · 2/3 Stage 2 harness and dataset** | `seed-stage2.sql`, generalised `run.sh`, `stage2.js`, per-tier invariants, diagnostics profile, P0 calibration script |
| **S2 · 3/3 Stage 2 measurements and report** | P0, A1, A2, the S steps, report |
| *(conditional)* `perf/<issue>-…` | Only if a real problem is measured: one PR per fix |

## 11. Explicitly not in Stage 2

| Item | Arrives when |
|---|---|
| Search, filters (city, date, category), sorting by popularity, customer accounts and history | Stage 3 |
| Popularity skew, spikes, on-sales, idempotency | Stage 4 |
| Fetch tuning, caching, indexes beyond §4, pool or JVM tuning | Only if Stage 2 measurements show a real problem, one change at a time |

## 12. Assumption register additions

| Choice | Fine now because | Could matter when (HYPOTHESIS) |
|---|---|---|
| Lazy associations mapped to DTOs (§2.1) | Correct; simple | Page size × associations × request rate grows |
| Lock on the tier row | Contention per tier, not per event | One hot tier at an on-sale (Stage 4) |
| `priceFrom` / `ticketsAvailable` computed from loaded tiers | Few tiers per event | — |
| No index on `event_performer(performer_id)` | No query uses it | Performer pages (not planned) |
| Dataset B partly outside `shared_buffers` | Realistic | Cache-miss latency at high load |

## 13. Decisions needed

| # | Decision | Recommendation |
|---|---|---|
| **S2-D1** | Write associations "straightforward" (§2.1), no fetch tuning until measured | **Approve.** This is the competent default; pre-tuning would be speculative |
| **S2-D2** | Venue, performer and tier live in the `event` module | Approve (no requirement for a separate module) |
| **S2-D3** | Breaking change: `tierId` required when booking | Approve (pre-1.0, no external clients) |
| **S2-D4** | Two datasets (A migrated Stage 1, B platform) and separate A1/A2 runs | Approve (separates code effect from data effect) |
| **S2-D5** | Knee criteria in §7.4 | Approve or adjust |
| **S2-D6** | Step ladder 50 → 100 → 200 → 400 → 800 → … (capped by P0) | Approve |

**Status: all six decisions approved as recommended (2026-10-23).** Implementation has not started.
