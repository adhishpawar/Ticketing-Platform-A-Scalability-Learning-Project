# Project Roadmap — End-to-End Plan

How the project will be built, measured and evolved from the first commit to the target-scale result. This is a **plan shape**, not a timeline: stages complete when their acceptance criteria are met, not by date.

Related docs:

| Doc | Contents |
|---|---|
| `00-investigation-design.md` | Environment limits, metrics, tooling, risks |
| `01-evolution-proposal.md` | Domain choice and stage hypotheses (source of truth for evolution) |
| `02-stage-1-plan.md` | Detailed Stage 1 design and acceptance criteria |
| `03-development-workflow.md` | Branches, issues, PRs |

> Every stage after Stage 1 is **provisional**. What we actually measure decides the real path. A predicted problem that never appears is recorded as a result, not forced.

---

## 1. The big picture

```mermaid
flowchart LR
    P0[Phase 0<br/>Design & setup] --> S1[Stage 1<br/>Healthy baseline]
    S1 --> S2[Stage 2<br/>Multi-venue]
    S2 --> S3[Stage 3<br/>Search & history]
    S3 --> S4[Stage 4<br/>Big on-sales]
    S4 --> S5[Stage 5<br/>Online payment]
    S5 --> S6[Stage 6<br/>Holds & background jobs]
    S6 --> S7[Stage 7<br/>Multiple instances]
    S7 --> S8[Stage 8<br/>Target scale]
    S8 --> F[Final report<br/>bottleneck-migration story]
```

Each arrow is a **requirement change**: a new business need, more data or more traffic. Problems come from those changes, never from planted bad code.

---

## 2. The core loop every stage follows

```mermaid
flowchart TD
    A[New requirement] --> B[Stage plan doc<br/>scope + acceptance criteria]
    B --> C[Design: domain, APIs, schema,<br/>transactions, assumption register]
    C --> D[Implement on feature branches<br/>one PR per unit of work]
    D --> E{mvnw verify green?<br/>tests incl. PostgreSQL ITs}
    E -- no --> D
    E -- yes --> F[Merge to main]
    F --> G[Grow dataset + update k6 scenario<br/>for the new requirement]
    G --> H[Run load test<br/>3 repetitions, identical conditions]
    H --> I[Record baseline<br/>docs/stages/NN-*.md]
    I --> J{Healthy at this<br/>stage's workload?}
    J -- yes --> K[Stage complete<br/>record in stage doc]
    K --> A
    J -- no --> L[Investigation loop<br/>see §3]
    L --> H
```

---

## 3. The investigation loop (only when a measurement shows a problem)

```mermaid
flowchart TD
    O[Observation<br/>e.g. p95 rises, errors appear] --> M[Collect metrics<br/>k6, Prometheus, pg_stat_*]
    M --> EV[Gather evidence<br/>thread dumps, JFR, EXPLAIN, pg_locks]
    EV --> HY[Form HYPOTHESIS]
    HY --> EX[Controlled experiment<br/>to confirm or reject]
    EX --> RC{Root cause<br/>proven?}
    RC -- no --> HY
    RC -- yes --> PI[Open issue<br/>evidence + reproduction]
    PI --> RT[Write automated reproduction<br/>failing test or load scenario]
    RT --> OP[Compare solution options<br/>pick lowest-level fix]
    OP --> FX[Fix PR: ONE controlled change]
    FX --> RR[Re-run SAME workload,<br/>dataset, environment]
    RR --> BA{Before/after<br/>improved?}
    BA -- no --> HY
    BA -- yes --> NB{New bottleneck<br/>appeared?}
    NB -- yes --> O
    NB -- no --> DONE[Document result,<br/>close issue]
```

Rules inside the loop:

- **Don't solve the metric itself.** For example, "the pool is full" doesn't mean "make the pool bigger". Ask *why* connections are held.
- **One change per experiment**, so its effect can be attributed.
- **Infrastructure isn't the first answer.** No Redis, more instances, bigger pools or more threads until code, transaction, SQL and concurrency causes have been ruled out.

---

## 4. Phases and stages in detail

### Phase 0 — Design & setup ✅

| Item | Output |
|---|---|
| Problem framing, domain choice | `00`, `01` |
| Stage 1 plan with verified versions | `02` |
| Workflow | `03`, this roadmap |
| Repo | GitHub repo, `main` branch, first commit |

### Stage 1 — Healthy baseline (next)

**Requirement:** one venue lists events and customers book tickets; they pay at the door.

```mermaid
flowchart LR
    s1[Skeleton<br/>Boot 4.1.1, Java 21] --> s2[Event schema<br/>Flyway + Testcontainers]
    s2 --> s3[Admin API<br/>create/update]
    s3 --> s4[Public API<br/>list/detail]
    s4 --> s5[Booking schema]
    s5 --> s6[Booking flow<br/>row lock + concurrency ITs]
    s6 --> s7[Booking lookup]
    s7 --> s8[Module boundary test]
    s8 --> s9[Docker runtime<br/>CPU-pinned]
    s9 --> s10[Seed dataset]
    s10 --> s11[k6 + Prometheus]
    s11 --> s12[3 baseline runs<br/>stage record]
```

| Aspect | Content |
|---|---|
| Architecture | Modular monolith (`event`, `booking`, `shared`) + PostgreSQL |
| Correctness | Event row lock + DB `CHECK`; concurrency tests |
| Workload | 50 users, ~10 s think time (≈5 req/s, verified from k6) |
| Dataset | About a year of operation: ~360 events, ~46K bookings |
| Exit | Acceptance criteria AC1–AC12 in `02` §13 met; baseline recorded |

### Stage 2 — Multi-venue platform

| Aspect | Plan |
|---|---|
| Requirement | Other venues join; events gain venue, performers, price tiers |
| Build | Venue/performer/tier model; richer listing and detail pages |
| Data | ~200 venues, ~20K events, ~1M bookings |
| Measure | Queries per request on the listing; latency vs page size |
| Hypothesis | **N+1 queries** on listing |
| Reproduction if it appears | Query-count regression test (page of 50 → bounded query count) |

### Stage 3 — Search, filters & history at scale

| Aspect | Plan |
|---|---|
| Requirement | Filter by city/date/category; sort; customers see their booking history |
| Build | Customer module (identity arrives here); search endpoints |
| Data | ~10M bookings, ~500K customers (calibrated to hardware) |
| Measure | `pg_stat_statements` top queries, `EXPLAIN (ANALYZE, BUFFERS)` |
| Hypothesis | **Slow API due to DB**: plans, sorts, deep OFFSET, COUNT |
| Also | Phase 0 calibration of the load-generator and environment ceilings before load grows |

### Stage 4 — Big on-sales

| Aspect | Plan |
|---|---|
| Requirement | Popular events sell thousands of tickets in minutes |
| Build | Spike-shaped k6 scenarios (open model, arrival rate) |
| Measure | Lock waits on hot event rows, Hikari pending/acquire, per-event booking latency |
| Hypotheses | **Row-lock contention** on popular events; **duplicate submissions** from double-clicks/retries (business correctness, tracked separately); possible pool pressure |

### Stage 5 — Online payment

| Aspect | Plan |
|---|---|
| Requirement | Customers must pay when booking |
| Build | Payment stub service (configurable latency/failures) integrated into the booking flow; idempotency becomes mandatory |
| Measure | Connection hold time, Hikari pending, Tomcat busy threads, payment latency |
| Hypothesis | **Transaction held across the external call → connection pool exhaustion** |
| Also | Failure modes: paid but rolled back; timeout with unknown outcome |

### Stage 6 — Ticket holds & background processing

| Aspect | Plan |
|---|---|
| Requirement | Hold tickets 10 min while paying; release unpaid holds; reconcile late payments |
| Build | Hold state, expiry job, reconciliation job |
| Expectation | Probably healthy on one instance. Race between expiry and payment confirmation to be checked |

### Stage 7 — Multiple instances

| Aspect | Plan |
|---|---|
| Requirement | Availability: a restart or crash must not lose an on-sale |
| Build | 2+ app instances behind a load balancer (the LB enters here) |
| Measure | Duplicate job executions, total DB connections (instances × pool) |
| Hypothesis | **Distributed coordination**: jobs run on every instance; JVM-local locks stop protecting anything |
| Options to evaluate | DB lease/ShedLock, `SKIP LOCKED` work claiming, advisory locks; Redis only if required |

### Stage 8 — Target scale

| Aspect | Plan |
|---|---|
| Requirement | Headline on-sale at target workload M (users + req/s defined after Stage 4 calibration) |
| Run | Full journey (browse → hold → pay → confirm), steady state + soak |
| Output | Claim limited to the stated workload, dataset and hardware |

---

## 5. Expected bottleneck migration (hypothesis, to be compared with reality)

```mermaid
flowchart LR
    B0[Healthy<br/>baseline] --> B1[Query volume<br/>N+1]
    B1 --> B2[Query plans<br/>slow SQL]
    B2 --> B3[Row-lock<br/>contention]
    B3 --> B4[Connection pool<br/>via tx + external call]
    B4 --> B5[Distributed<br/>coordination]
    B5 --> B6[App CPU / GC /<br/>serialization?]
```

The real order is whatever the measurements show. A difference from this prediction is a finding.

---

## 6. Execution environment per run

```mermaid
flowchart LR
    subgraph Host[Laptop: 4 cores / 8 threads, 7.7 GB]
        K6[k6<br/>CPUs 0-1] -->|HTTP| APP[Spring Boot<br/>CPUs 2-3]
        APP -->|JDBC| PG[(PostgreSQL<br/>CPUs 4-5)]
        PR[Prometheus<br/>CPU 6] -.scrape.-> APP
    end
```

Every run follows the same procedure: reset + seed data → `ANALYZE` → reset stats → warm-up → steady phase → collect k6, Prometheus, DB stats and container stats → verify invariants → `results/stage-N/<run>/`.

Escalation: if the laptop can't produce a clean signal (for example, the load generator saturates), move to separate cloud VMs. That's documented as an environment change, not an app fix.

---

## 7. GitHub workflow per stage

Issues exist **only for real, observed problems**. A healthy stage has none.

```mermaid
flowchart TD
    SP[Stage plan doc] --> FB[feature/sN-* branches]
    FB --> PR1[PRs: tests + docs<br/>merge commits, no squash]
    PR1 --> M[main]
    M --> LT[Load test + stage record]
    LT -->|real problem observed| PIss[Issue<br/>evidence-first]
    PIss --> PB[perf/N-* branch]
    PB --> PR2[Fix PR: one change<br/>+ before/after + regression test]
    PR2 --> M
    LT -->|healthy, no issues| C[Stage complete]
```

---

## 8. Deliverables at the end

| Deliverable | Where |
|---|---|
| Working system with full evolution history | Git history, one stage at a time |
| Per-stage records (requirement → measurements → problems → fixes) | `docs/stages/` |
| Raw results for every run | `results/` |
| Regression tests reproducing every problem found | `src/test`, `loadtest/` |
| Final report: the bottleneck-migration story with evidence | `docs/stages/final-report.md` |

## 9. Ground rules (always on)

1. Never plant a problem, and never optimise without measurement.
2. One change at a time, under an identical workload, dataset and environment.
3. Label every claim FACT / ASSUMPTION / HYPOTHESIS / MEASURED RESULT.
4. New components need a requirement or a proven root cause.
5. Keep correctness first: faster but wrong is a failure.
