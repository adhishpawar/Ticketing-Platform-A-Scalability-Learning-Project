# Run 20261101T081235Z-8d659fd-smoke

Mode: smoke · commit `8d659fdf40` · analysis window 40 s of steady state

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
| 350 | 4.60 | 4.97 | 0.925 | 53.9 | 31.0 | 99.4 | 183.7 | 566.0 | 713.8 | 0 |

| Endpoint | Samples | Mean | p50 | p95 | p99 | Max (ms) |
|---|---|---|---|---|---|---|
| `GET /api/bookings/{reference}` | 9 | 13.4 | 11.9 | 23.2 | 26.8 | 27.6 |
| `GET /api/events` | 162 | 86.1 | 42.6 | 328.3 | 678.2 | 713.8 |
| `GET /api/events/{id}` | 106 | 19.0 | 11.2 | 44.3 | 91.7 | 401.0 |
| `GET /api/venues/{id}/events` | 51 | 43.1 | 39.8 | 88.6 | 105.0 | 110.8 |
| `POST /api/events/{id}/bookings` | 22 | 26.9 | 19.9 | 31.8 | 119.6 | 142.9 |

## Server side (Prometheus, same window)

| Metric | Value |
|---|---|
| Requests/s (server) | 4.60 |
| Server latency p50 / p95 / p99 (ms, histogram buckets) | 29.8 / 310.9 / 667.8 |
| HTTP statuses | 200: 173, 201: 11 |
| Process CPU avg / max (% of the container's CPUs) | 15.2 / 38.7 |
| Requests in flight, time-averaged (Little's Law) | 0.291 |
| Heap used max (MB, of 512) | 242.0 |
| GC (G1, from gc.log): pauses / total / max (ms) / full GCs | 2 / 662.9 / 625.6 / 0 |
| JVM live threads max | 41 |
| Thread states max | blocked: 0, new: 0, runnable: 13, terminated: 0, timed-waiting: 9, waiting: 22 |
| Tomcat threads busy max, 5 s samples / current max (of 200) | 3 / 10 |
| Hikari connections in use, time-averaged (Little's Law, of 10) | 0.230 |
| Hikari active, 5 s samples: avg / max | 0.88 / 3 |
| Hikari pending max | 0 |
| Hikari acquire mean / p99 / max (ms) | 0.610 / 8.74 / 247.87 |
| Hikari connection hold mean / p99 / max (ms) | 46.06 / 503.32 / 1505.0 |
| Hikari timeouts | 0 |

## Containers (docker stats, 5 s samples; 100 % = one CPU)

| Container | CPU avg % | CPU max % | Memory (last) | Samples |
|---|---|---|---|---|
| 29-app-1 | 27.1 | 62.7 | 655.4MiB | 5 |
| 29-k6-run-9ddda209acce | 33.3 | 72.5 | 87.33MiB | 5 |
| 29-postgres-1 | 7.8 | 15.9 | 324.7MiB | 5 |
| 29-prometheus-1 | 0.3 | 0.5 | 68.27MiB | 5 |

## PostgreSQL (5 s samples, max in window)

Connections active 0 · idle 10 · idle in transaction 0 · waiting locks 0 · total 10 (7 samples). Invariant violations: 0. Statement statistics: `db-stats.txt`.
