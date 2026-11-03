# Run 20261101T085112Z-8d659fd

Mode: baseline · commit `8d659fdf40` · analysis window 580 s of steady state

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
| 3005 | 4.92 | 4.99 | 0.986 | 20.4 | 19.2 | 33.7 | 42.5 | 99.2 | 490.8 | 0 |

| Endpoint | Samples | Mean | p50 | p95 | p99 | Max (ms) |
|---|---|---|---|---|---|---|
| `GET /api/bookings/{reference}` | 63 | 8.2 | 6.3 | 16.0 | 38.2 | 63.2 |
| `GET /api/events` | 1363 | 28.2 | 22.9 | 49.6 | 121.2 | 358.0 |
| `GET /api/events/{id}` | 874 | 6.7 | 5.2 | 13.0 | 27.6 | 61.1 |
| `GET /api/venues/{id}/events` | 462 | 25.7 | 22.0 | 48.0 | 125.3 | 199.1 |
| `POST /api/events/{id}/bookings` | 243 | 18.5 | 13.7 | 29.0 | 77.5 | 490.8 |

## Server side (Prometheus, same window)

| Metric | Value |
|---|---|
| Requests/s (server) | 4.92 |
| Server latency p50 / p95 / p99 (ms, histogram buckets) | 17.9 / 38.1 / 67.0 |
| HTTP statuses | 200: 2622, 201: 232 |
| Process CPU avg / max (% of the container's CPUs) | 4.9 / 21.5 |
| Requests in flight, time-averaged (Little's Law) | 0.087 |
| Heap used max (MB, of 512) | 342.3 |
| GC (G1, from gc.log): pauses / total / max (ms) / full GCs | 7 / 942.7 / 335.3 / 0 |
| JVM live threads max | 41 |
| Thread states max | blocked: 0, new: 0, runnable: 12, terminated: 0, timed-waiting: 9, waiting: 22 |
| Tomcat threads busy max, 5 s samples / current max (of 200) | 3 / 10 |
| Hikari connections in use, time-averaged (Little's Law, of 10) | 0.073 |
| Hikari active, 5 s samples: avg / max | 0.08 / 1 |
| Hikari pending max | 0 |
| Hikari acquire mean / p99 / max (ms) | 0.252 / 1.60 / 8.31 |
| Hikari connection hold mean / p99 / max (ms) | 13.80 / 59.31 / 190.0 |
| Hikari timeouts | 0 |

## Containers (docker stats, 5 s samples; 100 % = one CPU)

| Container | CPU avg % | CPU max % | Memory (last) | Samples |
|---|---|---|---|---|
| 29-app-1 | 9.8 | 56.7 | 661.3MiB | 74 |
| 29-k6-run-0241ba955d2e | 24.5 | 71.2 | 60.03MiB | 74 |
| 29-postgres-1 | 4.2 | 15.2 | 345.9MiB | 74 |
| 29-prometheus-1 | 0.4 | 7.1 | 71.98MiB | 74 |

## PostgreSQL (5 s samples, max in window)

Connections active 0 · idle 10 · idle in transaction 1 · waiting locks 0 · total 10 (101 samples). Invariant violations: 0. Statement statistics: `db-stats.txt`.
