# Run 20261110T111636Z-086f514

Mode: baseline · commit `086f514d7b` · analysis window 280 s of steady state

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
| 6200 | 20.11 | 19.98 | 1.007 | 8.2 | 7.2 | 12.2 | 14.3 | 25.1 | 276.6 | 0 |

| Endpoint | Samples | Mean | p50 | p95 | p99 | Max (ms) |
|---|---|---|---|---|---|---|
| `GET /api/bookings/{reference}` | 148 | 5.2 | 4.6 | 7.4 | 10.5 | 57.4 |
| `GET /api/events` | 2742 | 9.4 | 8.4 | 15.2 | 24.5 | 106.4 |
| `GET /api/events/{id}` | 1886 | 4.9 | 4.2 | 8.0 | 12.9 | 109.3 |
| `GET /api/venues/{id}/events` | 892 | 8.3 | 7.2 | 14.4 | 23.1 | 114.4 |
| `POST /api/events/{id}/bookings` | 532 | 13.9 | 10.3 | 20.9 | 101.0 | 276.6 |

## Server side (Prometheus, same window)

| Metric | Value |
|---|---|
| Requests/s (server) | 20.11 |
| Server latency p50 / p95 / p99 (ms, histogram buckets) | 6.3 / 12.9 / 22.0 |
| HTTP statuses | 200: 5141, 201: 491 |
| Process CPU avg / max (% of the container's CPUs) | 8.4 / 23.6 |
| Requests in flight, time-averaged (Little's Law) | 0.142 |
| Heap used max (MB, of 512) | 332.5 |
| GC (G1, from gc.log): pauses / total / max (ms) / full GCs | 7 / 380.4 / 96.9 / 0 |
| JVM live threads max | 41 |
| Thread states max | blocked: 0, new: 0, runnable: 14, terminated: 0, timed-waiting: 9, waiting: 22 |
| Tomcat threads busy max, 5 s samples / current max (of 200) | 4 / 10 |
| Hikari connections in use, time-averaged (Little's Law, of 10) | 0.106 |
| Hikari active, 5 s samples: avg / max | 0.09 / 2 |
| Hikari pending max | 0 |
| Hikari acquire mean / p99 / max (ms) | 0.055 / 0.99 / 5.94 |
| Hikari connection hold mean / p99 / max (ms) | 5.16 / 17.86 / 264.0 |
| Hikari timeouts | 0 |

## Containers (docker stats, 5 s samples; 100 % = one CPU)

| Container | CPU avg % | CPU max % | Memory (last) | Samples |
|---|---|---|---|---|
| 29-app-1 | 15.1 | 38.0 | 667.6MiB | 36 |
| 29-k6-run-124328e7fd4d | 2.8 | 6.7 | 81.55MiB | 36 |
| 29-postgres-1 | 6.0 | 14.5 | 335MiB | 36 |
| 29-prometheus-1 | 0.5 | 7.5 | 28.4MiB | 36 |

## PostgreSQL (5 s samples, max in window)

Connections active 1 · idle 10 · idle in transaction 1 · waiting locks 0 · total 10 (49 samples). Invariant violations: 0. Statement statistics: `db-stats.txt`.
