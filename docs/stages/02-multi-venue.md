# Stage 2 — Performance & Evaluation Report: Multi-venue Platform

| | |
|---|---|
| **Report ID** | PER-S2-001 |
| **Stage / release** | Stage 2: venues, performers, price tiers · code measured: `8d659fd` (before the fix), `086f514` (after the fix, PR #11) |
| **Date** | 2026-11-10 |
| **Status** | Final |
| **Verdict** | **PASS WITH OBSERVATIONS.** One real problem was measured (N+1 on the list endpoints, issue #9), root-caused and fixed with one change. After the fix there is no knee up to 800 users. A low-load tail-latency effect remains and is attributed to the environment (§8, O3; NOT VERIFIED) |

Format: `docs/templates/performance-report.md`. Plan, decisions and acceptance criteria: `docs/05-stage-2-plan.md`.

---

## 1. Executive summary

Stage 2 turns the single-venue system into a platform: venues, performers, and 1–5 price tiers per event, with booking per tier (inventory locked per tier row). All functional requirements and API changes shipped in PR #8; the load harness and dataset B in PR #10.

The prediction made before coding came true: mapping a page of lazily loaded events ran **one statement per event per association**. Measured on the realistic dataset B (200 venues, 20,000 events, about 940K bookings), a page of 20 events cost **102 SQL statements** (Stage 1: 2). At 50 users it doubled the list latency; from about 400 users it held database connections long enough to **queue requests behind the pool** (up to 151 waiting, acquire p99 up to 1.9 s) and produced multi-second tail stalls.

The fix (issue #9, PR #11) loads a page in **4 statements** (5 for a venue page) whatever its size. Same workload, same dataset, after the fix:

- **Baseline (50 users, 3 runs):** p95 39–44 ms → **17–31 ms**; list mean 26–28 ms → 12–22 ms.
- **400 users (3 runs each side):** p95 104–139 ms → **19–20 ms** in 2 of 3 runs; pool queueing 55 → 0.
- **Ladder after the fix:** throughput follows the closed-model law to **80 req/s at 800 users** with p95 flat at **about 14.5 ms**; nothing saturates.
- **Correctness:** 0 errors and 0 inventory-invariant violations in every valid run.

The most important remaining observation: at *low* load (50–100 users) latency and GC pauses are worse than at 200–800 users. Lower load being slower points at the laptop (CPU power management, JIT warm-up), not the application. It is recorded, not acted on.

## 2. Objectives and scope

**Questions this stage answers**
1. Did the Stage 2 code alone (same data shape as Stage 1) change performance? (A1)
2. What is the Stage 2 baseline on platform-sized data? (A2)
3. Where does it degrade as users grow, and why? (step ladder, statements per request)
4. Is any degradation a real problem, and does one controlled fix remove it? (issue #9)

**In scope:** `GET /api/events`, `GET /api/venues/{id}/events`, `GET /api/events/{id}`, `POST /api/events/{id}/bookings`, `GET /api/bookings/{reference}`.

**Out of scope:** admin endpoints (not in the workload); popularity skew, bursts and on-sales (Stage 4); search, filters and sorting (Stage 3); `GET /api/events/{id}` statement count (7 on dataset B; not a problem at the measured loads, see O5).

## 3. System under test

Unchanged from Stage 1 except the domain: modular monolith (Spring Boot 4.1.1, Java 21, Hibernate 7.4.5, HikariCP pool 10, Tomcat 200 threads), PostgreSQL 18.6.

| Change since Stage 1 | Where |
|---|---|
| `venue`, `performer`, `event_performer`, `price_tier` tables; capacity, price and sold counter moved from `event` to `price_tier` (migrations V3–V5, Stage 1 data backfilled) | PR #8 |
| Booking requires `tierId`; the inventory lock is on the **tier** row | PR #8 |
| List endpoints load a page in 4 statements (`EventListAssembler`, bulk queries, `PriceTier.lowestPrice/totalAvailable`) | PR #11 |
| `diagnostics` Spring profile (Hibernate statistics), used by no measurement run | PR #10 |

JVM: `-Xms512m -Xmx512m -XX:+UseG1GC`, UTC, GC log, JFR default profile. Open Session in View off. No Hibernate fetch tuning settings.

## 4. Test environment

Windows 11 laptop, 8 logical CPUs, Docker Desktop on WSL 2. **New since Stage 1:** a `.wslconfig` caps the Docker VM at 4 GB RAM, 8 CPUs, 2 GB swap (added after Docker crashed twice from host memory pressure).

| Container | CPUs (cpuset) | Memory |
|---|---|---|
| k6 | 0–1 | 256 MB (A1/A2) or 1 GB (steps; see O6) |
| app | 2–3 | 1 GB, heap 512 MB |
| PostgreSQL | 4–5 | 1 GB, `shared_buffers` 128 MB |
| Prometheus | 6 | 256 MB |

**P0 (generator and environment ceiling, MEASURED):** k6 with no think time against `/actuator/health` peaks at **about 3,900 req/s at 100 users**, limited by the **app container's 2 CPUs** (186–200 %), not by k6 (40–119 % of its 200 %). The Stage 2 workload at 800 users is 80 req/s, about 2 % of that ceiling.

## 5. Workload model (all ASSUMPTIONS, plan §7.3)

| | Stage 1 workload (A1) | Stage 2 workload (A2, steps) |
|---|---|---|
| Users | 50 | 50 (A2); 100, 200, 400, 800 (steps) |
| Think time | Exponential, mean 10 s | Same |
| Mix | list 60 %, event 30 %, book 8 %, booking 2 % | list 45 %, venue page 15 %, event 30 %, book 8 %, booking 2 % |
| Event choice | Uniform over upcoming events | Same (10,000 upcoming) |
| Run shape | 2 min warm-up + 10 min steady | A2: same. Steps: 1 min + 5 min |
| Repeats | 3 | A2: 3. Steps: 1, the 400-user step 3 per side |
| Predicted X | N ÷ (Z + R) ≈ 5 req/s | ≈ 5 req/s at 50 users, ≈ 80 req/s at 800 |

**Datasets** (deterministic SQL, seeded after migrations):

| | Content | Size |
|---|---|---|
| A | Stage 1 shape in the Stage 2 schema: 1 venue, 360 events × 1 tier, 46,630 bookings, no performers | small |
| B | 200 venues, 5,000 performers, 20,000 events (10,000 upcoming), 40,001 tiers, 50,000 bill entries, **937,541 bookings**; seeds in 60 s | **201 MB** (predicted 250–350 MB: refuted, smaller) |

## 6. Results

### 6.1 Run validity

Every run reported below has 0 errors, 0 invariant violations, a throughput within 2 % of the closed-model law, and k6 within its CPU limit (≤ 70 % of its 2 CPUs) and memory. Excluded as invalid (§8, O6–O8): the first step ladder (k6 out of memory), two step runs from the same defect, and two A2 runs interrupted by a Docker engine failure.

Runs on code that was not yet committed record `git_dirty` in `environment.txt` (A1, pre-fix A2 and ladder, the three post-fix 400-user runs). All runs from `086f514` are clean.

### 6.2 Throughput (MEASURED RESULT)

| Run | Users | X (req/s) | Law ratio |
|---|---|---|---|
| A1 (3 runs) | 50 | 5.06 – 5.11 | 1.01 – 1.02 |
| A2 before / after | 50 | 4.92 / 4.90 – 4.94 | 0.98 – 0.99 |
| Steps after the fix | 100 / 200 / 400 / 800 | 9.83 / 20.11 / 40.26 / **80.13** | 0.99 – 1.01 |

Throughput never limited the system in any run. Degradation in Stage 2 is in **latency**, not throughput.

### 6.3 Latency: client side (k6, ms)

**A1: Stage 1 workload, dataset A, Stage 2 code before the fix (3 runs) against the Stage 1 baseline**

| | Stage 1 | A1 |
|---|---|---|
| Mean / p95 | 5.2–5.6 / 8.9–10.2 | 9.4–10.0 / 16.3–17.0 |
| `GET /api/events` mean / p95 | 5.6–5.9 / 8.0–9.7 | 12.1–12.8 / 17.5–18.5 |
| Other endpoints | — | within about 1 ms of Stage 1 |

**A2: Stage 2 workload, dataset B, 50 users (3 runs each)**

| | Before the fix | After the fix |
|---|---|---|
| Mean | 18.6 – 20.4 | 10.3 / 17.6 / 15.9 |
| p95 | 38.6 – 44.1 | **17.2 / 24.4 / 31.3** |
| p99 | 73 – 99 | 43.5 / 81.5 / 73.1 |
| Max | 177 – 491 | 247 / 1,863 / 422 |
| `GET /api/events` mean / p95 | 26–28 / 44–50 | 11.7–21.9 / 18.6–32.9 |
| `GET /api/venues/{id}/events` mean / p95 | 24–26 / 42–48 | 11.4–18.1 / 17.6–34.2 |
| `GET /api/events/{id}` mean | 6.4 – 7.0 | 6.3 – 11.1 |
| `POST …/bookings` mean | 15 – 19 | 14 (run 1) |

**Step ladder, Stage 2 workload, dataset B**

| Users | p95 before | p95 after | p99 before → after | Max before → after |
|---|---|---|---|---|
| 200 | 87 | **14.3** | 335 → 25 | 1,376 → 277 |
| 400 | 139 (1 run); 114, 104 (reruns) | **14.7** (ladder); 19, 104, 20 (3 runs) | 551–1,710 → 31 | 1,823–4,654 → 324 |
| 800 | 242 | **14.5** | 1,892 → 56 | 5,951 → 537 |

The 100-user step is discussed separately in §8, O3.

### 6.4 Latency: server side (Micrometer histogram buckets, ms)

| Run | p50 / p95 / p99 |
|---|---|
| A2 before (3 runs) | 17.1–18.1 / 36.8–39.3 / 67–76 |
| A2 after (3 runs) | 7.9–11.8 / 15.4–27.7 / 33–67 |
| After the fix, 200 / 400 / 800 users | 6.3 / 12.9 / 22; 5.4 / 13.3 / 26; 5.0 / 12.8 / 36 |

Server and client agree within a few milliseconds, so the latency is spent in the application and database, not in the network or k6.

### 6.5 Errors

None. HTTP statuses in every valid run are 200 and 201 only. Booking conflicts (409 for a sold-out tier) are business outcomes and were counted separately; they were rare because selection is uniform.

### 6.6 Resource utilisation: application

| Run | App CPU avg / max (docker, 100 % = 1 CPU) | Tomcat busy max | Hikari pending max | Acquire p99 (ms) | Connection hold mean (ms) |
|---|---|---|---|---|---|
| A2 before | 9–10 % / 31–57 % | 3 | 0 | 1.1–1.7 | n/a |
| 400 users before (3 runs) | 65–72 % / 154–189 % | 54–82 | **0 / 55 / 56** | 212–1,386 | 26–34 |
| 800 users before | 95 % / 178 % | 182 of 200 | **151** | 1,881 | n/a |
| A2 after | ≤ 5.5 % process | n/a | 0–1 | n/a | 5.9–9.7 |
| 400 users after (ladder) | 20 % / 54 % | 10 | **0** | 0.99 | **5.0** |
| 800 users after | 32 % / 105 % | 31 | **0** | 0.99 | **5.1** |

Heap stays below 355 MB of 512 MB in every run. No full GC in any run. GC pause behaviour is the subject of O3.

### 6.7 Resource utilisation: database

| Run | Statements in the run window | Cache hit | PostgreSQL CPU avg |
|---|---|---|---|
| A2 before | 212,603 – 214,164 | 99.9 % | 4 % |
| A2 after | **16,360 – 16,454** (13× fewer) | 99.9 % | n/a |
| 800 users before / after | n/a / 137,334 | 99.97 % | 62 % / 21 % |

**Statements per request** (`loadtest/statements-per-request.sh`: 50 sequential requests per endpoint, counted with `pg_stat_statements`):

| Endpoint | Stage 1 | Dataset A before → after | Dataset B before → after |
|---|---|---|---|
| `GET /api/events?size=20` | 2 | 43 → **4** | 102 → **4** |
| `GET /api/venues/{id}/events?size=20` | — | 44 → **5** | 104 → **5** |
| `GET /api/events/{id}` | not measured | 4 → 4 | 7 → 7 |
| `GET /api/bookings/{reference}` | not measured | 3 → 3 | 3 → 3 |
| `POST /api/events/{id}/bookings` | not measured | 4 → 4 | 3.2 → 3.2 |

No deadlocks or temp files were recorded in any run. Dataset B (201 MB) is larger than `shared_buffers` but the working set of upcoming events stayed cached (99.9 % hit).

### 6.8 Run-to-run variation

The three before/after 400-user runs and the three A2 runs on each side show the size of the noise on this laptop: p95 at 400 users after the fix was 19, **104**, 20 ms; A2 after the fix 17, 24, 31 ms. Single runs are indications, not results; every claim above uses the range of three runs where three exist.

## 7. Correctness verification

- **Functional tests:** 31 unit and 71 integration tests, green on `086f514`. They cover the domain rules, PostgreSQL constraints, the migration of Stage 1 data to V5, every API change, per-tier concurrency (including two tiers of one event booked at once) and module boundaries.
- **Statement-count regression test:** `EventListStatementCountIT` fails if a list page's statement count depends on the page size or exceeds 4 (5 for a venue page).
- **Invariant after every run:** `tier.tickets_booked ≤ capacity` and `= Σ booking.quantity` for every tier: **0 violations in every run**.

## 8. Analysis and observations

**O1. N+1 on the list endpoints (MEASURED, ROOT CAUSE, fixed).**
The plan predicted about 60 statements for a page of 20 (PREDICTION, §2.1). Measured: 43 on dataset A, **102** on dataset B. ROOT CAUSE: `EventListItem.of(Event)` read the lazy `venue`, `tiers` and `performers` (and each performer) of every event, so each read fired its own query: per page, 20 tier queries, 20 bill queries, about 45 performer lookups and about 16 venue lookups. Each statement takes about 0.015 ms inside PostgreSQL; the cost was the about 100 sequential round trips and the entity work around them. Fixed in PR #11 (issue #9) by loading the page, its tiers and its performers' names in 3 queries plus the count.

**O2. Pool queueing and tail stalls from about 400 users were caused by O1 (MEASURED by intervention).**
Before the fix, from 400 users the pool queued (pending 55–151, acquire p99 up to 1.9 s) although only 1.4–2.4 connections were in use on average, and the tail reached seconds while the median stayed at 23–25 ms. After the fix (one change, same workload): connection hold time fell from 26–34 ms to 5–7 ms, pending to 0 in 4 of 5 runs at 400–800 users (one run: 6), and p99 at 800 users from 1,892 to 56 ms. The N+1 held each list request's connection for about 100 round trips; that was the bottleneck.

**O3. Low-load tail latency and long GC pauses (MEASURED symptom, cause NOT VERIFIED).**
At 100 users the tail is worse than at 200–800 users on the same code: p95 35–89 ms (short warm-up, 4 runs) against about 14.5 ms, and the median 11 ms against 6 ms. GC pauses of 0.4–2.3 s appear in the 50- and 100-user runs.
- A longer warm-up (2 + 10 min) removed most of the extreme tail at 100 users (p99 70 ms, max 317 ms) but not the higher median. HYPOTHESIS H3 (JIT warm-up scales with the request count) is **partly supported**.
- GC logs show real GC work (`User` ≈ 2 × `Real`), not a frozen VM. Some long pauses are a `Pause Remark` after a cycle triggered by `CodeCache GC Threshold`, but that trigger fired in clean runs too.
- Leading HYPOTHESIS H4: the host CPU clocks down when load is light (power management), so every request and every GC is slower at low load. It fits "less load, slower", the long GC CPU times and the run-to-run noise. **NOT VERIFIED.** Test: rerun A2 plugged in with the Windows "Best performance" power mode.
- No issue is opened: nothing points at the application, and our rule requires evidence of a real problem.

**O4. List pages order by `starts_at` only (observation, unchanged).** Events with the same start time have no guaranteed order between pages, so paging may repeat or skip one. Dataset B has many same-time events. Pre-existing; not measured as a user-visible problem. It becomes relevant with Stage 3's sorting and filtering.

**O5. `GET /api/events/{id}` runs 7 statements on dataset B** (one per association and performer). Not a problem at the measured loads (mean 6–11 ms); left as it is.

**O6. Harness defects found and fixed during the stage.**
- k6 ran out of memory in the first ladder: the first version of `stage2.js` stored all targets in one `SharedArray` element, which k6 re-parsed on every read. Fixed (one element per event); the invalid runs were discarded.
- The P0 summary labels a step "valid" from k6's CPU only; the real ceiling was the app's CPU. Read P0 from the CPU columns, not the label.

**O7. Pre-fix measurements carry `git_dirty`.** The code measured was the committed code plus the harness changes in progress; the application code itself was the merged Stage 2 code.

**O8. Docker Desktop failed during the stage** (twice from host memory pressure, once with an engine error during a run). Each failure produced no result and was rerun.

**O9. Booking path is healthy.** Booking stayed fast (p50 11.3 ms at 800 users before the fix; mean 14 ms in A2 after it), and the per-tier lock showed no contention under uniform selection. Hot-tier contention is a Stage 4 question.

## 9. Comparison with previous stage

| | Stage 1 baseline | Stage 2, A1 (Stage 1 workload, before the fix) | Stage 2, A2 after the fix (Stage 2 workload) |
|---|---|---|---|
| Users / X | 50 / 5.1 req/s | 50 / 5.1 req/s | 50 / 4.9 req/s |
| p95 | 8.9 – 10.2 ms | 16.3 – 17.0 ms | 17.2 – 31.3 ms |
| List statements per request | 2 | 43 | 4 |

A1 was not rerun after the fix, so the code-only comparison after the fix is NOT VERIFIED; with 4 statements per list on dataset A it is expected to be close to Stage 1. A2 is not directly comparable to Stage 1: it adds the venue page, richer responses and a dataset 20× larger.

## 10. Issues found

| Issue | Problem | Resolution |
|---|---|---|
| [#9](https://github.com/adhishpawar/Ticketing-Platform-A-Scalability-Learning-Project/issues/9) | List endpoints run about 100 SQL statements per request (N+1) | Fixed by [PR #11](https://github.com/adhishpawar/Ticketing-Platform-A-Scalability-Learning-Project/pull/11), before/after in §6 |

No other issue: O3 is attributed to the environment and O4–O5 are not measured problems.

## 11. Risks, limitations and threats to validity

- **One laptop.** Absolute numbers are not capacity claims. The 4 GB WSL cap is new since Stage 1.
- **Low-load noise (O3).** At 50–100 users single runs can differ by 2–5× on p95. Low-load numbers in this report have wide ranges.
- **Steps are single runs** (except 400 users) with a 1-minute warm-up, which under-warms low-load steps.
- **Uniform event selection** hides hot-spot behaviour (Stage 4).
- **No knee was found after the fix up to 800 users.** The real limit is above 80 req/s; the app's CPU ceiling for trivial requests is about 3,900 req/s (P0). Higher steps were not run.

## 12. Recommendations and next steps

1. **Stage 3** (search, filtering, history at scale): plan it with O4 in mind; deep `OFFSET`, `COUNT` and sorting are its expected problem area.
2. **Measurement hygiene for Stage 3:** scale warm-up with load (or use a fixed request count), and check H4 (power mode) before relying on low-load tail numbers.
3. **Merge the concurrency tests** (`test/s1-concurrency-check`) after adapting the last-seats race to tiers.
4. Leave `GET /api/events/{id}` (O5) until a measurement shows it matters.

### Acceptance criteria checklist (`05-stage-2-plan.md` §9)

| # | Criterion | Status |
|---|---|---|
| S2-AC1 | Build green; Stage 1 tests adapted | Done |
| S2-AC2 | Migrations on an empty DB and on Stage 1 data, invariants preserved | Done (`MigrationIT`, dataset A runs) |
| S2-AC3 | New constraints enforced by PostgreSQL | Done |
| S2-AC4 | Per-tier inventory correct under concurrency | Done (ITs; 0 violations after every run) |
| S2-AC5 | Module boundaries pass | Done |
| S2-AC6 | P0 ceiling measured | Done (§4; see O6 on reading it) |
| S2-AC7 | A1 and A2 baselines, 3 valid runs each | Done (A2 before and after the fix) |
| S2-AC8 | Load stepped until a knee or the environment ceiling | Done: knee 200–400 users before the fix; none up to 800 after |
| S2-AC9 | Statements per request measured against the prediction | Done (§6.7, O1) |
| S2-AC10 | Real problem: issue → evidence → one-change fix → same-step rerun | Done (#9, PR #11) |
| S2-AC11 | This report | Done |

## Appendix

### A. Raw results (`results/stage-2/`)

| Folder | Content |
|---|---|
| `a1/`, `a1-recheck/` | A1 (3 runs) and the generalised-runner check |
| `a2/` | A2 before the fix (3 runs) |
| `a2-after-n1/` | A2 after the fix (3 runs) |
| `p0/` | Environment ceiling |
| `statements/` | Statements per request, datasets A and B, before (`dataset-*.md`) and after (`after-dataset-*.md`) |
| `step-100vu/` … `step-800vu/` | Ladder before the fix |
| `n1-before-400vu/`, `n1-after-400vu/` | 400-user before/after for issue #9 |
| `after-n1-step-*vu/`, `after-n1-step-100vu-repeat/`, `after-n1-step-100vu-longwarm/` | Ladder after the fix and the O3 investigation |

Raw k6 logs, JFR recordings and GC logs are kept locally and are not committed.

### B. How to reproduce

```bash
loadtest/run-p0.sh 30
loadtest/run.sh --scenario stage1 --dataset A --label a1
loadtest/run.sh --scenario stage2 --dataset B --label a2
K6_MEM=1g loadtest/run.sh --scenario stage2 --dataset B --vus 400 --ramp 30 --hold 30 --steady 300 --label step-400vu
loadtest/statements-per-request.sh B results/stage-2/statements/dataset-B.md
```

### C. Metric definitions

As in the Stage 1 report (§C). Additionally: **statements per request** = application statements in `pg_stat_statements` (excluding monitoring and transaction control) divided by the number of sequential requests sent to one endpoint; **law ratio** = measured X ÷ N / (Z + R) with R the measured mean response time.
