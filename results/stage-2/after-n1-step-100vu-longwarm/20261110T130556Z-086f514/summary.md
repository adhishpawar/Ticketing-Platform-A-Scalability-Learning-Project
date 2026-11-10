# Run 20261110T130556Z-086f514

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
| 6040 | 9.92 | 9.98 | 0.994 | 15.5 | 11.6 | 27.6 | 36.4 | 70.5 | 316.5 | 0 |

| Endpoint | Samples | Mean | p50 | p95 | p99 | Max (ms) |
|---|---|---|---|---|---|---|
| `GET /api/bookings/{reference}` | 127 | 10.7 | 8.2 | 23.5 | 40.5 | 41.9 |
| `GET /api/events` | 2728 | 18.3 | 13.3 | 38.6 | 81.4 | 316.5 |
| `GET /api/events/{id}` | 1771 | 9.6 | 6.5 | 22.4 | 41.1 | 266.5 |
| `GET /api/venues/{id}/events` | 920 | 16.9 | 12.0 | 42.5 | 74.4 | 143.9 |
| `POST /api/events/{id}/bookings` | 494 | 20.1 | 14.6 | 39.8 | 86.5 | 314.7 |

## Server side (Prometheus, same window)

| Metric | Value |
|---|---|
| Requests/s (server) | 9.92 |
| Server latency p50 / p95 / p99 (ms, histogram buckets) | 10.3 / 32.6 / 58.9 |
| HTTP statuses | 200: 5280, 201: 474 |
| Process CPU avg / max (% of the container's CPUs) | 9.3 / 37.1 |
| Requests in flight, time-averaged (Little's Law) | 0.132 |
| Heap used max (MB, of 512) | 339.8 |
| GC (G1, from gc.log): pauses / total / max (ms) / full GCs | 9 / 1563.2 / 395.5 / 0 |
| JVM live threads max | 42 |
| Thread states max | blocked: 1, new: 0, runnable: 12, terminated: 0, timed-waiting: 20, waiting: 22 |
| Tomcat threads busy max, 5 s samples / current max (of 200) | 10 / 11 |
| Hikari connections in use, time-averaged (Little's Law, of 10) | 0.098 |
| Hikari active, 5 s samples: avg / max | 0.11 / 2 |
| Hikari pending max | 0 |
| Hikari acquire mean / p99 / max (ms) | 0.378 / 3.06 / 34.15 |
| Hikari connection hold mean / p99 / max (ms) | 9.49 / 44.96 / 264.0 |
| Hikari timeouts | 0 |

## Containers (docker stats, 5 s samples; 100 % = one CPU)

| Container | CPU avg % | CPU max % | Memory (last) | Samples |
|---|---|---|---|---|
| 29-app-1 | 16.9 | 92.6 | 680.3MiB | 72 |
| 29-k6-run-05bf1e34a1af | 2.7 | 6.1 | 52.26MiB | 72 |
| 29-postgres-1 | 5.5 | 21.1 | 374MiB | 72 |
| 29-prometheus-1 | 0.6 | 9.8 | 63.01MiB | 72 |

## PostgreSQL (5 s samples, max in window)

Connections active 1 · idle 10 · idle in transaction 1 · waiting locks 0 · total 10 (98 samples). Invariant violations: 0. Statement statistics: `db-stats.txt`.
