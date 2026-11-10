# Run 20261110T120307Z-086f514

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
| 3060 | 9.95 | 9.97 | 0.998 | 29.6 | 11.6 | 27.5 | 55.8 | 437.2 | 2154.3 | 0 |

| Endpoint | Samples | Mean | p50 | p95 | p99 | Max (ms) |
|---|---|---|---|---|---|---|
| `GET /api/bookings/{reference}` | 79 | 40.2 | 10.4 | 219.0 | 426.9 | 538.5 |
| `GET /api/events` | 1386 | 33.6 | 12.8 | 49.9 | 474.2 | 2154.3 |
| `GET /api/events/{id}` | 892 | 21.9 | 6.4 | 30.7 | 421.8 | 2087.7 |
| `GET /api/venues/{id}/events` | 435 | 27.1 | 12.1 | 57.0 | 399.4 | 1561.3 |
| `POST /api/events/{id}/bookings` | 268 | 34.6 | 16.1 | 124.5 | 409.8 | 476.0 |

## Server side (Prometheus, same window)

| Metric | Value |
|---|---|
| Requests/s (server) | 9.95 |
| Server latency p50 / p95 / p99 (ms, histogram buckets) | 10.6 / 57.7 / 420.1 |
| HTTP statuses | 200: 2541, 201: 244 |
| Process CPU avg / max (% of the container's CPUs) | 12.0 / 52.6 |
| Requests in flight, time-averaged (Little's Law) | 0.274 |
| Heap used max (MB, of 512) | 223.2 |
| GC (G1, from gc.log): pauses / total / max (ms) / full GCs | 8 / 1389.1 / 586.9 / 0 |
| JVM live threads max | 50 |
| Thread states max | blocked: 0, new: 0, runnable: 21, terminated: 0, timed-waiting: 27, waiting: 12 |
| Tomcat threads busy max, 5 s samples / current max (of 200) | 14 / 18 |
| Hikari connections in use, time-averaged (Little's Law, of 10) | 0.190 |
| Hikari active, 5 s samples: avg / max | 0.30 / 8 |
| Hikari pending max | 0 |
| Hikari acquire mean / p99 / max (ms) | 0.807 / 4.07 / 889.37 |
| Hikari connection hold mean / p99 / max (ms) | 18.40 / 348.30 / 1473.0 |
| Hikari timeouts | 0 |

## Containers (docker stats, 5 s samples; 100 % = one CPU)

| Container | CPU avg % | CPU max % | Memory (last) | Samples |
|---|---|---|---|---|
| 29-app-1 | 28.2 | 201.1 | 612.9MiB | 36 |
| 29-k6-run-d0a2d4d9b87f | 2.2 | 6.9 | 47.2MiB | 36 |
| 29-postgres-1 | 8.0 | 29.8 | 360.5MiB | 36 |
| 29-prometheus-1 | 0.5 | 6.3 | 32.28MiB | 36 |

## PostgreSQL (5 s samples, max in window)

Connections active 1 · idle 10 · idle in transaction 1 · waiting locks 0 · total 10 (48 samples). Invariant violations: 0. Statement statistics: `db-stats.txt`.
