# Run 20261110T123521Z-086f514

Mode: baseline · commit `086f514d7b` · analysis window 580 s of steady state

## Validity checks (not performance targets)

- PASS: unexpected_statuses_zero
- PASS: checks_all_passed
- PASS: throughput_matches_model_within_10pct
- PASS: k6_cpu_max_below_70pct_of_2_cpus
- PASS: invariants_hold

## Client side (k6, steady scenario)

X = server-side requests/s inside the analysis window; prediction uses k6's mean response time R.

| k6 requests | Measured X (req/s) | Predicted N/(Z+R) | Ratio | Mean | p50 | p90 | p95 | p99 | Max (ms) | 409s |
|---|---|---|---|---|---|---|---|---|---|---|
| 2993 | 4.90 | 4.99 | 0.982 | 17.6 | 11.6 | 19.9 | 24.4 | 81.5 | 1863.4 | 0 |

| Endpoint | Samples | Mean | p50 | p95 | p99 | Max (ms) |
|---|---|---|---|---|---|---|
| `GET /api/bookings/{reference}` | 62 | 16.5 | 9.3 | 81.2 | 99.1 | 102.1 |
| `GET /api/events` | 1345 | 21.9 | 12.9 | 25.7 | 97.3 | 1863.4 |
| `GET /api/events/{id}` | 875 | 11.1 | 6.5 | 15.0 | 33.8 | 1653.4 |
| `GET /api/venues/{id}/events` | 463 | 16.0 | 12.4 | 24.5 | 50.8 | 860.9 |
| `POST /api/events/{id}/bookings` | 248 | 19.9 | 14.7 | 29.9 | 94.4 | 536.4 |

## Server side (Prometheus, same window)

| Metric | Value |
|---|---|
| Requests/s (server) | 4.90 |
| Server latency p50 / p95 / p99 (ms, histogram buckets) | 10.2 / 21.9 / 66.8 |
| HTTP statuses | 200: 2607, 201: 236 |
| Process CPU avg / max (% of the container's CPUs) | 5.0 / 40.4 |
| Requests in flight, time-averaged (Little's Law) | 0.058 |
| Heap used max (MB, of 512) | 309.3 |
| GC (G1, from gc.log): pauses / total / max (ms) / full GCs | 6 / 2546.1 / 2139.8 / 0 |
| JVM live threads max | 43 |
| Thread states max | blocked: 0, new: 0, runnable: 20, terminated: 0, timed-waiting: 21, waiting: 22 |
| Tomcat threads busy max, 5 s samples / current max (of 200) | 7 / 11 |
| Hikari connections in use, time-averaged (Little's Law, of 10) | 0.043 |
| Hikari active, 5 s samples: avg / max | 0.10 / 9 |
| Hikari pending max | 1 |
| Hikari acquire mean / p99 / max (ms) | 0.279 / 1.84 / 27.31 |
| Hikari connection hold mean / p99 / max (ms) | 8.06 / 44.10 / 267.0 |
| Hikari timeouts | 0 |

## Containers (docker stats, 5 s samples; 100 % = one CPU)

| Container | CPU avg % | CPU max % | Memory (last) | Samples |
|---|---|---|---|---|
| 29-app-1 | 12.1 | 200.0 | 683.3MiB | 74 |
| 29-k6-run-062068c2d9e4 | 1.3 | 2.5 | 43.22MiB | 74 |
| 29-postgres-1 | 3.0 | 15.6 | 372.1MiB | 74 |
| 29-prometheus-1 | 0.4 | 9.2 | 56.38MiB | 74 |

## PostgreSQL (5 s samples, max in window)

Connections active 1 · idle 10 · idle in transaction 1 · waiting locks 0 · total 10 (101 samples). Invariant violations: 0. Statement statistics: `db-stats.txt`.
