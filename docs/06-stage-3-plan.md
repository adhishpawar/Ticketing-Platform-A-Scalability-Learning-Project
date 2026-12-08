# Stage 3 Plan — Search, Filtering and History at Scale

Status: **Approved 2026-11-17** (S3-D1 to S3-D7 as recommended). Implementation in progress (S3 · 1/3).
Date: 2026-11-17
Source of truth for evolution: `01-evolution-proposal.md` → Stage 3. Previous stage: `stages/02-multi-venue.md`.
Workflow: `03-development-workflow.md`. Report format: `templates/performance-report.md`.

Tags: **FACT / ASSUMPTION / HYPOTHESIS / PREDICTION / MEASURED RESULT / NOT VERIFIED.**

---

## 1. Requirement (ASSUMPTION: our fictional client)

> "Customers want to find events by city, date and category, and sort them by date or by popularity. Customers who book often want to see all their bookings, across the years, in one place."

| Stage 2 | Stage 3 |
|---|---|
| One list of upcoming events, soonest first; one list per venue | **Search**: filter by city, date range and category; sort by date or popularity |
| Events have no category | An event has **one category** |
| No customer identity: name and email are copied onto each booking | **Customers** have an account; a booking belongs to a customer |
| A booking is found only by its reference | A customer sees **their own booking history**, newest first, paged |

## 2. What changes, and what stays the same

- **Stays the same:** modular monolith, one JVM, PostgreSQL 18.6; booking correctness rule (lock tier row → check → update → insert → commit); Hikari/Tomcat/JVM configuration; container cpusets and memory (PostgreSQL stays at **1 GB**); k6 closed model; the run procedure from Stage 2.
- **New module `customer`:** identity is a new business capability, not part of the event catalogue. `booking` depends on `customer`'s public contract; `customer` depends on nothing.
- **Search** lives in the `event` module (it reads the catalogue). **History** lives in the `booking` module.

### 2.1 How the code will be written (decision S3-D4 / S3-D5)

The same rule as Stages 1 and 2: **write it the way a competent developer would for the current requirement, neither worse nor better.**

| Choice | What we'll do | Why it's the competent default |
|---|---|---|
| Search query | One JPQL/SQL query with optional predicates (`city`, `from`, `to`, `category`), returned through the Stage 2 list assembler | Reuses the fixed list path; no N+1 |
| Paging | Spring Data `Pageable` with `OFFSET` and a total count | The standard approach for paged APIs; keyset paging only if measured |
| Popularity | Tickets sold in the last 30 days, **computed in the search query** (`join booking … group by`) | The simplest correct implementation |
| Sort order | Always ends with `id` as a tie-break (fixes Stage 2 O4 for the new endpoints) | Stable paging is a correctness requirement, not tuning |
| Indexes | Only those required by a known access pattern: `booking(customer_id, created_at)` for history; `event(category_id)` foreign key. **No** indexes for search predicates up front | Indexing for every filter combination before measuring is speculative |

## 3. Domain model (Stage 3)

```
Customer (new)                      Category (new)
id, email (unique), name,           id, name (unique)
password_hash, created_at

Event (changed)                     Booking (changed)
+ category_id → Category            + customer_id → Customer (NOT NULL after backfill)
                                    (customer_name / customer_email kept as the booking's snapshot)
```

Rules:
- Booking requires an authenticated customer. The booking keeps the name and email as they were at booking time.
- Popularity = Σ `booking.quantity` for the event with `created_at` in the last 30 days.

## 4. Database migrations

| Migration | Content |
|---|---|
| `V6__add_categories.sql` | `category`; `event.category_id` (FK, NOT NULL after backfill to a "General" category) |
| `V7__add_customers.sql` | `customer` (unique email); `booking.customer_id` (FK); backfill one customer per distinct booking email (no password: cannot log in until they set one) |
| `V8__booking_history_index.sql` | `booking(customer_id, created_at desc)` |

## 5. API

| Endpoint | Change |
|---|---|
| **new** `GET /api/events/search?city&from&to&category&sort=date\|popularity&page&size` | Upcoming events matching the filters; same item shape as the list (plus `category`) |
| **new** `POST /api/customers` | Register (name, email, password ≥ 12 chars; BCrypt) |
| **new** `GET /api/me/bookings?page&size` | The authenticated customer's bookings, newest first |
| `POST /api/events/{id}/bookings` | **Breaking:** requires an authenticated customer (HTTP Basic); name and email come from the account |
| `GET /api/bookings/{reference}` | **Breaking** (changed 2026-12-03 after review): requires the signed-in customer who made the booking; anyone else gets 404 |
| **new** `POST /api/admin/categories`; `POST/PUT /api/admin/events` | Takes `categoryId` |

## 6. Dataset C (ASSUMPTIONS, deterministic seed)

| Item | Value |
|---|---|
| Venues / performers / events | As dataset B (200 / 5,000 / 20,000), across **40 cities** and **12 categories** |
| Customers | **500,000**, each with a password hash (one shared precomputed hash, so seeding is fast) |
| Bookings | **About 10,000,000**, spread over 3 years; customers follow a skewed distribution (a few book often, most rarely) |

**PREDICTION:** about 2–3 GB including indexes, i.e. **2–3× the PostgreSQL container's 1 GB memory** and about 20× `shared_buffers`. This is the first stage where the data does not fit in memory. Seed time and size are measured and recorded. If the laptop cannot hold it (disk, WSL 4 GB cap), the size is reduced and the reduction is recorded, not hidden.

## 7. Testing flow

### 7.1 Functional tests (green on every commit)

| Layer | New / changed |
|---|---|
| Unit | Search criteria validation; popularity window; password rules |
| Repository IT | Search predicates and sort with ties; history ordering; backfill migration test (Stage 2 data → V8) |
| API IT | Search filters and paging; registration; authenticated booking; history only shows the caller's bookings |
| Concurrency IT | Existing per-tier races, now with authenticated customers; the Stage 1 last-seats race adapted to tiers (merging `test/s1-concurrency-check`) |
| Statement count | The Stage 2 guard extended to search: statements constant across page size |

### 7.2 Performance testing flow (same structure as Stage 2)

| Run | Purpose | Data | Workload | Repeats |
|---|---|---|---|---|
| **A1** | Code change alone | B | Stage 2 workload (adapted for authentication) | 3 |
| **A3** | Stage 3 baseline | **C** | Stage 3 workload at 50 users | 3 |
| **S** | Find the knee | C | Stage 3 workload at 100, 200, 400, 800 users | 1 each, 3 at the knee |
| **Q** | Query evidence | C | `EXPLAIN (ANALYZE, BUFFERS)` of the top statements from `pg_stat_statements` | once per suspect |
| **D** | Diagnosis at the knee only | C | Same as the knee step, diagnostics profile | 1 |

### 7.3 Stage 3 workload (ASSUMPTIONS)

| Parameter | Value |
|---|---|
| Users / think time | 50 at A3, stepped in S; think ~Exp(10 s) |
| Mix | search 35 % · list 15 % · venue page 10 % · view event 20 % · history 10 % · book 8 % · view booking 2 % |
| Search parameters | 70 % one filter, 25 % two, 5 % three; 70 % sort by date, 30 % by popularity |
| Paging | 70 % page 0; the rest pages 1–50 (deep pages are real user behaviour: "next" clicked many times) |
| History | Customers drawn with the same skew as the dataset (heavy bookers are looked up more) |
| Run shape | A3: 2 min warm-up + 10 min steady. Steps: **warm-up scaled to the step** (at least 3,000 requests before measuring; Stage 2 O3) |

### 7.4 Knee criteria (decided before measuring; unchanged from Stage 2)

A step is "degraded" when: throughput < 90 % of N ÷ (Z + R); p95 > 2× the A3 baseline; Hikari pending > 0 sustained, Tomcat busy > 80 %, or a container CPU > 80 % of its cpuset; any 5xx. A run is invalid if k6 CPU > 70 % of its CPUs or k6 memory reaches its limit.

### 7.5 Environment checks before measuring (Stage 2 lessons)

- Laptop plugged in, Windows power mode "Best performance"; recorded in `environment.txt` (tests Stage 2 hypothesis H4).
- P0 rerun; the P0 summary reports the limiting container, not only k6 (Stage 2 O6).

## 8. Predictions (written before coding; HYPOTHESES)

| # | Prediction | Why |
|---|---|---|
| P1 | **Sort by popularity** is the slowest search: it aggregates bookings for every candidate event on every request | 10M bookings, no index on `booking(event_id, created_at)` |
| P2 | **Deep pages** (page 30+) get slower roughly linearly with the page number | `OFFSET` reads and discards all earlier rows |
| P3 | The **total count** on filtered searches costs about as much as the page itself | `COUNT` must visit every matching row |
| P4 | Filters on `city` (a join through `venue`) and `category` without indexes fall back to scans; cheap while upcoming events are 10,000, but they grow with the catalogue | Planner choice depends on selectivity |
| P5 | **History** stays fast (index from V8) | Known access pattern, indexed by design |
| P6 | With data 2–3× larger than memory, **disk reads** appear in `EXPLAIN (BUFFERS)` and cache hit drops below Stage 2's 99.9 % | Working set no longer fits |

If a prediction is confirmed **and** it measurably degrades the system, it becomes a GitHub issue with evidence and gets one fix per `perf/<issue>` branch, re-measured on the same step. If it is confirmed but harmless, it is recorded as a MEASURED RESULT and left alone.

## 9. Acceptance criteria (Stage 3)

| # | Criterion |
|---|---|
| S3-AC1 | Build green; all earlier tests adapted (authentication) and passing |
| S3-AC2 | V6–V8 apply to an empty database and to a database holding Stage 2 data, invariants preserved |
| S3-AC3 | Search results are correct for every filter combination and paging is stable (no duplicates or gaps across pages) |
| S3-AC4 | A customer sees only their own bookings; booking requires authentication |
| S3-AC5 | Per-tier inventory still correct under concurrency; the Stage 1 race tests merged |
| S3-AC6 | Module boundaries pass (now 4 modules) |
| S3-AC7 | Environment checks (§7.5) and P0 recorded |
| S3-AC8 | A1 and A3 baselines: 3 valid runs each |
| S3-AC9 | Load stepped until a knee or the environment ceiling |
| S3-AC10 | Every prediction in §8 confirmed or refuted with `pg_stat_statements` and `EXPLAIN` evidence |
| S3-AC11 | Any real problem: issue → evidence → one-change fix → same-step rerun |
| S3-AC12 | Report `stages/03-search-and-history.md` |

## 10. Planned PRs

| PR | Content |
|---|---|
| **S3 · 1/3 Search, customers and history** | Migrations V6–V8, customer module, search and history endpoints, authenticated booking, tests (incl. merging the concurrency branch) |
| **S3 · 2/3 Stage 3 harness and dataset C** | `seed-stage3.sql`, `stage3.js` (authenticated users, search mix), scaled warm-up, P0 summary fix |
| **S3 · 3/3 Measurements and report** | A1, A3, steps, query evidence, report |
| *(conditional)* `perf/<issue>-…` | Only for a real, measured problem: one PR per fix |

## 11. Explicitly not in Stage 3

| Item | Arrives when |
|---|---|
| Popularity skew in *traffic*, spikes, on-sales, idempotent booking | Stage 4 |
| Online payment | Stage 5 |
| Full-text search, a search engine (Elasticsearch/OpenSearch), caches | Only if a measured problem requires them |
| Password reset, email verification, OAuth | Not needed for the requirement |

## 12. Assumption register additions

| Choice | Fine now because | Could matter when (HYPOTHESIS) |
|---|---|---|
| `OFFSET` paging | Most users stay on early pages | Deep pages under load (P2) |
| Live popularity aggregate | Correct and simple | Large booking table (P1) |
| No search indexes up front | Upcoming events are 10,000 | Catalogue growth, P4 |
| HTTP Basic for customers | Simple, stateless, tests easily | Real clients would want tokens; not a performance concern |
| One shared password hash in the seed | Seeding 500K BCrypt hashes would take hours | BCrypt cost per *login* is a real CPU cost under load (each authenticated request verifies a hash: watch app CPU) |

## 13. Decisions needed

| # | Decision | Recommendation |
|---|---|---|
| **S3-D1** | Customer identity: accounts with email + password (BCrypt), HTTP Basic on customer endpoints | Approve. Note: BCrypt on every request is a real CPU cost; it is part of the realistic system, measured, not avoided |
| **S3-D2** | One category per event, `category` table | Approve |
| **S3-D3** | Popularity = tickets sold in the last 30 days, computed in the search query | Approve (simplest correct version) |
| **S3-D4** | `OFFSET` paging with total count; stable sort with `id` tie-break | Approve |
| **S3-D5** | Indexes only for known access patterns (history, foreign keys); none for search up front | Approve |
| **S3-D6** | Dataset C ≈ 10M bookings / 500K customers; PostgreSQL stays at 1 GB so data outgrows memory | Approve, with the size reduced and recorded if the laptop cannot hold it |
| **S3-D7** | Booking requires an authenticated customer (breaking change) | Approve (pre-1.0, no external clients) |

**All seven decisions approved as recommended (2026-11-17).**
