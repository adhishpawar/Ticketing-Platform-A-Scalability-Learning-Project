# Spring Boot Scalability Investigation — Design Proposal (v0.1, DRAFT)

Status: **Partly superseded by `01-evolution-proposal.md`.** The "design everything up front with planted hypotheses H1–H6" approach is replaced by an evolving system. §0 (environment), §F (metrics), §I (tooling) and §J (risks) still apply.
Date: 2026-10-07

## How to read this document

Every substantive statement is tagged:

| Tag | Meaning |
|---|---|
| **FACT** | Backed by official docs / source / spec. The source is named. These come from my knowledge of those sources and **haven't been re-checked against the exact versions we'll pin**. Phase 0 includes checking each one against the pinned versions. |
| **ASSUMPTION** | A value we pick for the experiment. Arbitrary but explicit. |
| **HYPOTHESIS** | Something we suspect will be a bottleneck. Not true until measured. |
| **PREDICTION** | Arithmetic from assumptions and facts (e.g. Little's Law). It's falsifiable, so the measurements should confirm or refute it. |
| **MEASURED RESULT** | Empty until we run tests. |
| **PROPOSED SOLUTION** | A candidate fix. Not validated. |
| **NOT YET VERIFIED** | Something I can't currently support. |

---

## 0. The constraint that shapes everything: the hardware

**MEASURED RESULT (environment probe, 2026-10-07):**

| Item | Value |
|---|---|
| CPU | Intel i5-11300H, 4 cores / 8 threads |
| RAM | 7.7 GB |
| OS | Windows 11 Home |
| Java | JDK 21.0.1 installed |
| Docker | Docker Desktop installed, engine not running |
| k6, psql, Maven, Gradle | not installed |

Consequences:

1. **The load generator, Spring Boot, PostgreSQL and monitoring would all share 4 physical cores and about 8 GB.** They'll compete for CPU, and that competition hides the real bottleneck: you might "fix" the app only to see the load generator take the freed CPU. This is the biggest threat to the project's validity (see §J).
2. **75,000 real concurrent TCP connections from one machine isn't feasible.**
   - FACT (Microsoft docs, "default dynamic port range"): Windows ephemeral ports default to 49152–65535, which is 16,384 ports per (source IP → destination IP:port).
   - FACT (Linux kernel docs): `net.ipv4.ip_local_port_range` defaults to 32768–60999, which is about 28K ports.
   - FACT (Spring Boot application properties): `server.tomcat.max-connections` defaults to 8192.

   So "75K users, each holding its own keep-alive socket" needs several source IPs or machines. That makes it a networking and infrastructure experiment, which you explicitly said isn't the goal.

### Proposed resolution (decision needed: D1)

Model users **logically**, as sessions with think time, and drive the server with an **open-model arrival rate**. TCP connections are reused the way a reverse proxy or LB pool would reuse them. That keeps the experiment focused on application internals.

- PREDICTION (Little's Law, L = λ·W): at 2,500 RPS and 50 ms mean latency, the server has about **125 requests in flight**. It does not have 75,000. "75K users" stresses the server through **arrival rate**, not through 75K simultaneous threads. Showing this concretely is itself one of the project's learning outcomes.

Two environment options:

| Option | What it is | Pros | Cons |
|---|---|---|---|
| **A. Laptop, CPU-partitioned (recommended to start)** | Docker containers pinned to disjoint cores: load gen 2 logical CPUs, app 2, PG 2, monitoring 1–2 | Free, fast iteration, fully reproducible | Absolute numbers are small and not production-representative. M may need adjusting after calibration |
| **B. Cloud, 3–4 small VMs** | Separate VMs for load gen, app, DB and monitoring | No shared CPU, credible numbers, 75K real sockets possible with 2–3 load-gen VMs | Costs money; setup overhead |

Recommendation: do the whole bottleneck-migration loop on **A**. Move to **B** only if Phase 0 calibration shows the laptop can't produce a clean signal at M. The learning objective (why it degrades and how the bottleneck moves) doesn't depend on big absolute numbers. It depends on **ratios** (M ≥ 10N) and **clean attribution**.

---

## A. Problem candidates

| # | Problem | Subsystem | Why it appears only at scale | Expected bottleneck | Infra needed | Difficulty | Learning value |
|---|---|---|---|---|---|---|---|
| 1 | **Checkout holds a DB transaction across an external (payment) call** | Spring tx boundaries, HikariCP | Connection hold time = DB time + external latency. Throughput ceiling ≈ pool size ÷ hold time | Hikari pending threads, then Tomcat thread exhaustion | PG + payment stub | Low–Med | Very high |
| 2 | **Order-history N+1 (order → lines → product)** | JPA/Hibernate fetching | Queries per request grow with data per user. DB CPU and round trips multiply with RPS | DB CPU / query count / connection usage | PG | Low | Very high |
| 3 | **Hot-row inventory decrement (Zipf-popular products)** | PG row locks, tx duration | Lock wait grows superlinearly when many tx touch the same rows | `pg_locks` waits, lock-wait time, possible deadlocks | PG | Med | High |
| 4 | **Catalog listing: OFFSET pagination + missing index + entity serialization** | SQL, indexes, Jackson | OFFSET cost grows with page depth. Serializing entity graphs triggers lazy loads (OSIV) | DB CPU, app CPU/allocation | PG | Low–Med | High |
| 5 | **Shared, synchronized pricing/promotion component** | Java concurrency | A `synchronized` critical section serializes requests and only hurts when many threads arrive at once | `BLOCKED` threads, JFR monitor-enter events | none | Low | High |
| 6 | **Insert path with `IDENTITY` IDs + per-row saves** | Hibernate batching | FACT (Hibernate User Guide): IDENTITY generation disables JDBC insert batching, so N order lines cost N round trips | DB round trips, tx duration | PG | Low | Med–High |
| 7 | **Allocation-heavy request path (full entities → DTO → JSON)** | JVM / GC | Allocation rate scales with RPS × object graph size. GC frequency rises | GC pause %, allocation rate, app CPU | none | Med | Med–High |
| 8 | **Synchronous audit/event write on every request** | Tx scope, write amplification | Every request becomes a write, and WAL/fsync pressure rises with RPS | DB write latency, I/O | PG | Low | Med |
| 9 | **Background outbox/worker for order events** | Async processing | Producer rate exceeds consumer rate, so the queue grows without bound | Queue depth, worker saturation | PG (as queue) | Med–High | High, but adds scope |
| 10 | **Duplicate concurrent work (cache stampede on product details)** | Concurrency / caching | Many threads miss the cache at once and all recompute | Duplicate DB queries, CPU | none | Med | Med |

## B. Recommended problem: a "small shop" Order subsystem

Combine candidates **1, 2, 3, 4 and 5** (plus 6 and 7 as likely follow-ons) into **one small domain with 4 endpoints**. They are not five separate apps. One request mix exercises them all, so they **compete**, and whichever saturates first becomes the visible bottleneck. That competition is what makes the bottleneck *move*.

Why this candidate wins against your 10 criteria:

| Criterion | How it's met |
|---|---|
| Reproducible | Deterministic seeded dataset, scripted workload, pinned versions, containers |
| Measurable failure point | Hikari `pending`, `pg_locks`, `BLOCKED` threads and latency percentiles are all directly observable |
| Genuine internal bottleneck | Every hypothesis is in app, ORM or SQL code. None of them needs infrastructure to fix |
| Fixable in code | tx boundaries, fetch plans, SQL/indexes, lock strategy, concurrency design |
| Clear before/after | Same k6 script, same dataset snapshot, same CPU pinning |
| Bottleneck can move | Several independent ceilings with different saturation points (see the predictions in §E) |
| Small | ~4 entities, ~4 endpoints, 1 stub dependency |
| Real-world relevance | All of these are commonly reported in production post-mortems. That last point is anecdotal and **not yet verified** with specific sources |

### Honest caveat about realism (decision needed: D2)

We're writing the app, so the v0 problems are, strictly speaking, ours. To keep it honest, v0 will be written **the way a typical first-pass Spring Boot app is written**, with framework defaults left as they are and nothing contrived. Examples:

- FACT (Spring Boot docs): `spring.jpa.open-in-view` defaults to `true` (Boot logs a warning about it).
- FACT (JPA spec): `@ManyToOne` defaults to `FetchType.EAGER`.
- FACT (HikariCP README): `maximumPoolSize` defaults to 10 and `connectionTimeout` to 30 s.
- FACT (Spring Boot properties): `server.tomcat.threads.max` defaults to 200 and `accept-count` to 100.
- Other choices: entities returned straight from controllers, `@Transactional` on the whole service method, `IDENTITY` IDs.

Rules:

- Every v0 design choice gets written down **before** the first load test, in a "v0 code inventory".
- **We fix only what the measurements implicate.** If H5 (synchronized pricing) never shows up in the evidence, we don't touch it, and that becomes a result in its own right.

---

## C. Target workload

### Domain operations (the "request mix")

| Endpoint | What it does | Share (ASSUMPTION) | Type |
|---|---|---|---|
| `GET /products?category=&page=` | Paged catalog listing | 45% | read |
| `GET /products/{id}` | Product detail (Zipf-popular IDs) | 30% | read |
| `GET /users/{id}/orders?page=` | Order history with lines and product names | 15% | read |
| `POST /orders` | Checkout: price, reserve stock, call payment, persist order + lines | 10% | write |

Read:write ratio is 90:10 (ASSUMPTION, typical of browse-heavy commerce; **not verified** against any real traffic data).

### User model

- **ASSUMPTION:** a logical user sends one request every **~30 s** on average, with exponential think time (mean 30 s).
- So RPS = users ÷ 30.
- Users pick products with a **Zipf distribution** (s ≈ 1.0, ASSUMPTION), so popularity is skewed and hot rows exist.

| | Users | RPS | Checkouts/s |
|---|---|---|---|
| **N** (baseline) | 5,000 | ~167 | ~17 |
| **M** (target) | 75,000 | ~2,500 | ~250 |
| Ratio | 15× (satisfies M > 10N) | | |

### Payload (ASSUMPTION)

| Request | Size |
|---|---|
| Listing response | 20 items, ~4–6 KB JSON |
| Detail response | ~1 KB |
| History response | 10 orders × ~3 lines, ~5 KB |
| Checkout request | 1–5 lines, ~300 B |
| Payment stub | fixed **150 ms** latency + small jitter, ASSUMPTION modelling a typical PSP call (**not verified** against real PSP numbers) |

### Load stages (candidate; final stages chosen after Phase 0 calibration)

`5K → 10K → 15K → 20K → 30K → 40K → 50K → 60K → 75K` users, i.e. `167 → … → 2,500 RPS`.

Each stage runs:

- 2 min ramp
- **10 min steady state** (only steady-state data is analysed)
- 1 min cool-down

Full-target runs extend steady state to 20 min, and the final acceptance run includes a 60-min soak.

### Open vs closed model (important)

The arrival rate is generated with an **open model** (k6 `ramping-arrival-rate`). In a closed model, a slow server slows the load generator down, which hides queueing. That's the **coordinated omission** problem (FACT: Gil Tene's work; documented in the wrk2 README).

FACT (k6 docs): k6 reports `dropped_iterations` when it can't sustain the arrival rate. Any non-zero value makes the run invalid as a load measurement.

---

## D. Minimal architecture

```
 [CPU set 0-1]          [CPU set 2-3]                 [CPU set 4-5]
 ┌──────────┐  HTTP   ┌──────────────────────┐ JDBC ┌──────────────┐
 │   k6     │ ──────► │ Spring Boot (Tomcat) │ ───► │ PostgreSQL   │
 └──────────┘         │  catalog | orders    │      └──────────────┘
                      │  pricing | inventory │ HTTP ┌──────────────┐
                      └──────────────────────┘ ───► │ payment-stub │
                                 │ /actuator/prometheus  └──────────────┘
                      [CPU set 6-7] Prometheus + Grafana + postgres_exporter
```

| Component | Why it exists | Why not something else |
|---|---|---|
| **k6** | Generates the workload (see §I) | — |
| **Load balancer** | **Not included.** With one app instance it adds a hop and a possible bottleneck and teaches nothing here | Add it only if we later test multiple instances, which is out of scope |
| **Spring Boot app (single instance)** | System under test | One instance keeps attribution clean |
| **PostgreSQL** | Real locking, MVCC, planner and stats. Needed for H2, H3, H4 and H6 | H2/in-memory DBs don't reproduce any of these behaviours |
| **payment-stub** | Gives H1 a *real* external I/O wait (socket, HTTP client pool) rather than `Thread.sleep` | Minimal: WireMock-like, fixed delay |
| **Prometheus + Grafana** | Puts app, DB and load-gen metrics on one timeline. Essential for "what saturated first" | Kept off the measured CPUs |
| **postgres_exporter** | DB metrics in the same timeline | — |
| Redis / Kafka / K8s | **Excluded.** Nothing in the problem requires them yet | Added only if evidence demands it |

## E. Internal modules: bottleneck hypotheses

All of these are **HYPOTHESES**. The "PREDICTION" lines are arithmetic we'll check against measurements.

### H1 — Checkout transaction scope (OrderService + HikariCP)

- **HYPOTHESIS:** `@Transactional` around the whole checkout keeps a pooled connection held during the 150 ms payment call.
- **PREDICTION:**
  - Hold time ≈ 150 ms + ~20 ms of DB work ≈ 0.17 s.
  - With pool = 10: ceiling ≈ 10 ÷ 0.17 ≈ **59 checkouts/s**.
  - At a 10% checkout share, that's about **590 RPS ≈ 18K users**.
  - OSIV also holds connections for the *read* requests through serialization, so the real ceiling may be lower.
  - Expected knee: **somewhere between 10K and 20K users**.
  - Symptoms: `hikaricp.connections.pending` > 0, acquire time rises, Tomcat threads pile up in `TIMED_WAITING` inside `HikariPool.getConnection`, and reads slow down as well (shared pool).
- **PROPOSED SOLUTION:** shrink the tx boundary: reserve stock (tx 1) → pay (no tx) → confirm (tx 2), plus compensation on failure. Turn OSIV off.
- **Not a solution:** raising the pool size (see §15 of your brief).

### H2 — Order history fetching (OrderQueryService / Hibernate)

- **HYPOTHESIS:** history loads orders, then lazily loads lines and products per order. That's roughly 1 + 10 + 30 queries per request.
- **PREDICTION:** at 15% of 2,500 RPS ≈ 375 RPS × ~40 queries ≈ **15K queries/s from one endpoint**.
- **PROPOSED SOLUTION:** a fetch-join or `@EntityGraph` on a paged ID query, or a DTO projection.

### H3 — Inventory reservation (InventoryService / PG row locks)

- **HYPOTHESIS:** `SELECT … FOR UPDATE` or a pessimistic lock on Zipf-hot products. Lock wait grows as checkout concurrency rises, and inconsistent lock ordering across multi-line orders could cause **deadlocks**.
- **Expected:** this surfaces *after* H1 is fixed, because fixing H1 lets more checkouts in at once.
- **PROPOSED SOLUTION:** a single atomic conditional `UPDATE … SET stock = stock - ? WHERE id = ? AND stock >= ?`, plus deterministic lock ordering.

### H4 — Catalog listing (CatalogService / SQL + Jackson)

- **HYPOTHESIS:** `OFFSET` pagination without a `(category_id, …)` index, entity serialization pulling lazy relations, and `COUNT(*)` on every page.
- **PROPOSED SOLUTION:** a composite index, keyset pagination, DTO projections, and dropping or caching the total count.

### H5 — Pricing / promotion engine (PricingService / Java concurrency)

- **HYPOTHESIS:** a shared rule cache guarded by `synchronized` that rebuilds/evaluates rules per call serializes checkout and detail requests.
- **Expected:** this surfaces only once the DB-side bottlenecks are gone and the app CPU and threads are the busiest resource.
- **PROPOSED SOLUTION:** immutable rule snapshot + `volatile`/atomic swap, so the read path takes no lock.

### H6 — Allocation / GC (cross-cutting)

- **HYPOTHESIS:** full entity graphs → DTO → JSON allocate heavily, and GC CPU competes with request processing on 2 cores.
- **PROPOSED SOLUTION:** projections, streaming serialization, and reducing intermediate collections. **Heap is not resized** unless GC evidence shows heap sizing is the root cause.

### Expected (unverified) migration path

```
H1 (pool/tx) → H2/H4 (query volume, DB CPU) → H3 (row locks) → H5/H6 (app CPU/contention)
```

We'll compare the *actual* path to this prediction. Being wrong about the order is a perfectly good outcome.

---

## F. Metrics

### Load generator (k6)

- Achieved vs target RPS
- `dropped_iterations` (must be 0)
- `http_req_duration` p50/p95/p99/max, per endpoint
- Error and timeout rate
- k6's own CPU usage (**must stay < 70%**, otherwise the run is invalid)

### Application (Micrometer → Prometheus)

| Area | Metrics |
|---|---|
| HTTP | `http.server.requests` (per URI/status, histograms enabled) |
| Tomcat | busy/current threads, connections. FACT to check: `server.tomcat.mbeanregistry.enabled=true` is needed for thread metrics |
| HikariCP | `active`, `idle`, `pending`, `acquire` (time), `usage` (hold time), `timeout` |
| JVM | CPU, heap used/committed, allocation rate, GC pause count/time, live threads by state |
| Custom timers | Payment-call duration, checkout tx duration, queries-per-request (diagnostic runs only) |

### Database (postgres_exporter + SQL)

| Area | Source |
|---|---|
| Transactions/s, commits/rollbacks, deadlocks | `pg_stat_database` |
| Connections by state | `pg_stat_activity` (watch `idle in transaction`) |
| Per-query calls, mean/total time, rows | `pg_stat_statements` (FACT: requires `shared_preload_libraries`) |
| Lock waits | `pg_locks` joined with `pg_stat_activity` |
| Slow queries | `log_min_duration_statement`, `auto_explain` (diagnostic runs) |
| Buffer cache hit ratio, temp files | `pg_stat_database` |
| Container CPU, memory, disk I/O | cAdvisor or `docker stats` |

### Per-stage results table (one row per stage, kept in `results/`)

```
Stage | Users | Target RPS | Achieved RPS | p50 | p95 | p99 | Err% | App CPU | GC% | Tomcat busy | Hikari active/pending | Acquire p99 | DB TPS | DB CPU | Lock waits | Top query by total time
```

## G. Test methodology

0. **Phase 0 — Calibration & validity.** This phase has no app-logic tests.
   - Validate the CPU isolation.
   - Run k6 against a trivial `/ping` endpoint to find the **load-generator ceiling** and the **environment ceiling**. If the environment ceiling is below ~1.5× the target RPS of 2,500, revisit M or move to Option B.
   - Check every FACT against the pinned versions.
1. **Baseline at N.** Three repetitions to estimate run-to-run variance. Differences smaller than the variance are noise.
2. **Step load** through the stages. Record the table above.
3. **Find the knee:** the first stage where p95 rises disproportionately, achieved RPS < target, or any saturation signal is sustained (pending > 0, BLOCKED threads, lock waits).
4. **Investigate at the knee load**, not at 75K. For each one, record: Observation → Metric → Evidence (thread dump/JFR/pg_stat) → Hypothesis → Experiment → Result → Root cause.
5. **Fix one thing.** One commit, one change.
6. **Re-run the identical workload.** Same script, same dataset snapshot (restored from dump), same pinning, same warm-up. Compare before and after.
7. **Repeat** from step 2 until the success criteria hold at M.
8. **Acceptance:** full M for a 20-min steady state, plus a 60-min soak.

Every iteration ends with a write-up in `docs/iterations/NN-<bottleneck>.md`.

Hygiene for every run:

- Fresh DB restore from the same dump
- `ANALYZE`
- A fixed **JVM warm-up phase** (e.g. 3 min at 30% load, excluded from results)
- Identical JVM flags
- Nothing else running on the laptop

## H. Success criteria at M (PROPOSED targets, open for discussion)

| Criterion | Proposed | Rationale |
|---|---|---|
| p95, read endpoints | < 200 ms | Interactive-page budget (ASSUMPTION) |
| p95, checkout | < 600 ms | 150 ms payment stub + DB work + margin |
| p99, all | < 1 s | Tail bound |
| Error rate (incl. timeouts) | < 0.1% | |
| Achieved RPS | ≥ 99% of 2,500, `dropped_iterations` = 0 | Proves the open model was honoured |
| Hikari pending | p99 ≈ 0, acquire p99 < 10 ms | No connection queueing |
| Tomcat busy threads | < 70% of max, sustained | Headroom |
| GC | < 5% of wall time | |
| App CPU | < 75% sustained | Headroom for bursts |
| Stability | No upward latency trend across the steady state and soak; no growing heap after GC | No hidden queue growth or leaks |
| Correctness | Stock never negative; no duplicate orders; payment and order states reconcile | Faster-but-wrong is a failure |

## I. Tooling

### Load-testing tool comparison

| Tool | Model | Open-model arrival rate | Scripting | Efficiency per VU | Distributed | Metrics integration | Fit |
|---|---|---|---|---|---|---|---|
| **k6** | Go runtime, JS scripts | Yes, `ramping-arrival-rate` (FACT, k6 docs) | JS, versioned in git | High | k6-operator (OSS) or Grafana Cloud | Native Prometheus remote-write → **same Grafana as app metrics** | **Recommended** |
| **Gatling** | Async (Netty), Java/Kotlin/Scala DSL | Yes, open injection profiles (FACT, Gatling docs) | **Java DSL**, natural for a Java learner | High | Built-in clustering is an Enterprise feature (**not yet verified** for the current OSS version) | Excellent HTML reports; Prometheus/Graphite needs extra plumbing | Strong #2 |
| JMeter | One OS thread per virtual user (FACT) | Via plugins / throughput timers | GUI/XML | Low at high VU counts | Built-in remote mode | Plugins | Weaker here |
| Locust | Python/gevent | Mostly closed model; custom shapes | Python | Lower per core (**not yet verified** with numbers) | Built-in | Basic | Weaker here |
| wrk2 | C, constant throughput with CO correction | Yes (rate) | Lua, limited scenarios | Very high | No | None | Useful for **micro-calibration only** |

**Recommendation: k6.**

1. The open-model arrival-rate executors directly express "X users ≈ Y RPS".
2. `dropped_iterations` signals when the generator itself is the limit.
3. Thresholds encode §H as pass/fail in code.
4. Prometheus output puts load-gen and server metrics on **one Grafana timeline**, which is what attributing "what saturated first" needs.
5. It scales out (k6-operator) if we move to Option B.

**Gatling** is the alternative if you'd rather write the workload in Java.

### Profiling and diagnostics

| Tool | Why |
|---|---|
| **JFR** (`jcmd JFR.start`) | Low-overhead continuous profiling: CPU hot methods, allocation, monitor contention (H5), socket/JDBC waits. FACT (Oracle docs): the default profile is designed for production use with low overhead. Oracle claims ~1%, which is **not verified on this setup** |
| **JDK Mission Control** | To analyse JFR recordings |
| **async-profiler** | Wall-clock and lock flame graphs. FACT: supports Linux/macOS, not Windows, which is one more reason the app runs in a Linux container |
| `jcmd Thread.print` (thread dumps) | Pool waits show up as threads in `HikariPool.getConnection`. Taken as 3–5 dumps a few seconds apart, never just one |
| GC logs (`-Xlog:gc*:file=…`) | Pause and frequency evidence for H6 |
| Hibernate statistics / datasource-proxy | Queries per request (H2). **Diagnostic runs only**, because they add overhead |
| `pg_stat_statements`, `pg_locks`, `EXPLAIN (ANALYZE, BUFFERS)`, `auto_explain` | SQL-level root cause for H2, H3 and H4 |

### Versions (pin at implementation; to be confirmed)

- Java: the latest LTS (21 is installed; 25 is also an LTS, a decision for D5)
- Spring Boot: the current stable line
- PostgreSQL: the current stable major
- HikariCP: the version Boot manages

**Virtual threads stay off in v0.** Enabling them later is itself an interesting controlled experiment: it typically moves the bottleneck from Tomcat threads straight onto the connection pool. That's a hypothesis for later, not a fix.

### Dataset (ASSUMPTION; sized for the 8 GB machine)

| Table | Rows | Notes |
|---|---|---|
| users | 500,000 | |
| categories | 200 | |
| products | 100,000 | Zipf popularity |
| orders | 5,000,000 | ~10 per user, skewed |
| order_lines | ~15,000,000 | 1–5 per order |
| inventory | 100,000 | 1 per product |

- Estimated size is ~3–5 GB on disk (**not yet verified**; it'll be measured).
- The hot set (popular products + recent orders) fits in `shared_buffers` + OS cache, but the full dataset does not, which gives realistic cache behaviour.
- The generator is deterministic and seeded, and its output is snapshotted with `pg_dump` and restored before every run.

## J. Risks and mitigations

| Risk | Mitigation |
|---|---|
| **Shared CPU (load gen / app / DB / monitoring)** | Pin containers to disjoint cpusets. Phase 0 calibration. Watch k6's own CPU usage. Escalate to Option B if the signal isn't clean |
| **Load generator bottleneck** | Treat `dropped_iterations` > 0 or k6 CPU > 70% as an invalid run. Calibrate against `/ping` |
| **Network / sockets** | Logical-user model with reused connections (D1). Docker networking on one host, so latency ≈ 0, which is unrealistic. Optionally add a fixed delay with `tc netem` (a later decision) |
| **DB hardware (laptop SSD, Windows/WSL2 I/O)** | Record I/O wait. Keep the PG data volume inside the WSL2 filesystem, not a Windows bind mount (bind-mount I/O through WSL2 is known to be slow — **not yet verified** on this machine; Phase 0 will measure it) |
| **Unrealistic workload** | All mix, think-time and payload values are explicit ASSUMPTIONS in one config file, and their sensitivity can be tested |
| **Insufficient dataset** | 5M/15M rows; dataset size documented |
| **Measurement overhead** | Two run types: **measurement runs** (metrics only) and **diagnostic runs** (JFR detailed profile, Hibernate stats, `auto_explain`). Never compare across types |
| **Cache effects** | Fresh restore + `ANALYZE` + a fixed warm-up before each run. Don't rely on whether OS cache happens to be warm |
| **JVM warm-up (JIT)** | Fixed warm-up phase excluded from the analysis window |
| **Connection-pool effects** | The pool size stays fixed at the default (10) for every run unless pool sizing itself is proven to be the root cause |
| **Run-to-run noise** | 3× baseline repetitions. Report variance. Treat < 2× variance as "no change" |
| **Windows-specific behaviour** | Everything runs in Linux containers; the host only orchestrates |
| **Laptop thermal throttling** | Record CPU frequency, plug into AC power, use the same power profile every time |

---

## Decisions needed before implementation

| # | Decision | My recommendation |
|---|---|---|
| D1 | Logical users + open model (not 75K real sockets) | Yes |
| D2 | v0 written "first-pass style" with defaults; fix only what evidence implicates | Yes |
| D3 | Environment: laptop CPU-partitioned first, cloud only if calibration fails | Yes |
| D4 | Load tool: k6 (or Gatling if you prefer Java) | k6 |
| D5 | Java 21 (installed) vs Java 25 LTS | Java 21 (already installed), or upgrade if you want the latest JFR/GC features |
| D6 | Workload assumptions: 30 s think time, 45/30/15/10 mix, 150 ms payment stub, N = 5K, M = 75K | Accept as v1 assumptions and revisit after Phase 0 |
| D7 | Success thresholds in §H | Accept as proposed targets |
| D8 | Dataset sizes | Accept, adjusting if Phase 0 shows disk or RAM pressure |
