# Run 20261101T091919Z-8d659fd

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
| 3002 | 4.92 | 4.99 | 0.987 | 20.1 | 19.3 | 34.9 | 44.1 | 89.5 | 176.9 | 0 |

| Endpoint | Samples | Mean | p50 | p95 | p99 | Max (ms) |
|---|---|---|---|---|---|---|
| `GET /api/bookings/{reference}` | 62 | 11.1 | 6.7 | 20.4 | 109.7 | 117.2 |
| `GET /api/events` | 1360 | 27.8 | 22.9 | 50.2 | 102.4 | 176.9 |
| `GET /api/events/{id}` | 874 | 7.0 | 5.2 | 14.3 | 38.8 | 124.7 |
| `GET /api/venues/{id}/events` | 460 | 25.5 | 22.6 | 46.0 | 102.6 | 135.6 |
| `POST /api/events/{id}/bookings` | 246 | 16.7 | 12.8 | 35.4 | 64.2 | 120.5 |

## Server side (Prometheus, same window)

| Metric | Value |
|---|---|
| Requests/s (server) | 4.92 |
| Server latency p50 / p95 / p99 (ms, histogram buckets) | 18.1 / 39.3 / 76.2 |
| HTTP statuses | 200: 2623, 201: 233 |
| Process CPU avg / max (% of the container's CPUs) | 4.7 / 12.9 |
| Requests in flight, time-averaged (Little's Law) | 0.089 |
| Heap used max (MB, of 512) | 339.0 |
| GC (G1, from gc.log): pauses / total / max (ms) / full GCs | 4 / 470.0 / 135.9 / 0 |
| JVM live threads max | 41 |
| Thread states max | blocked: 0, new: 0, runnable: 12, terminated: 0, timed-waiting: 9, waiting: 22 |
| Tomcat threads busy max, 5 s samples / current max (of 200) | 2 / 10 |
| Hikari connections in use, time-averaged (Little's Law, of 10) | 0.075 |
| Hikari active, 5 s samples: avg / max | 0.08 / 1 |
| Hikari pending max | 0 |
| Hikari acquire mean / p99 / max (ms) | 0.220 / 1.67 / 5.99 |
| Hikari connection hold mean / p99 / max (ms) | 14.12 / 63.76 / 173.0 |
| Hikari timeouts | 0 |

## Containers (docker stats, 5 s samples; 100 % = one CPU)

| Container | CPU avg % | CPU max % | Memory (last) | Samples |
|---|---|---|---|---|
| 29-app-1 | 8.9 | 31.3 | 665.3MiB | 74 |
| 29-k6-run-94851eb76383 | 20.7 | 60.9 | 71.87MiB | 74 |
| 29-postgres-1 | 4.1 | 13.5 | 351.9MiB | 74 |
| 29-prometheus-1 | 0.4 | 5.8 | 76.47MiB | 74 |

## PostgreSQL (5 s samples, max in window)

Connections active 1 · idle 10 · idle in transaction 2 · waiting locks 0 · total 10 (101 samples). Invariant violations: 0. Statement statistics: `db-stats.txt`.
