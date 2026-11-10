# Run 20261110T112504Z-086f514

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
| 12492 | 40.26 | 39.97 | 1.007 | 7.5 | 6.2 | 11.4 | 14.7 | 30.7 | 324.3 | 0 |

| Endpoint | Samples | Mean | p50 | p95 | p99 | Max (ms) |
|---|---|---|---|---|---|---|
| `GET /api/bookings/{reference}` | 278 | 5.1 | 4.1 | 10.4 | 17.2 | 38.1 |
| `GET /api/events` | 5532 | 8.6 | 7.1 | 16.0 | 29.2 | 203.7 |
| `GET /api/events/{id}` | 3806 | 4.3 | 3.5 | 8.3 | 16.7 | 132.6 |
| `GET /api/venues/{id}/events` | 1814 | 7.7 | 6.1 | 14.9 | 33.2 | 196.8 |
| `POST /api/events/{id}/bookings` | 1062 | 13.6 | 9.1 | 22.8 | 127.3 | 324.3 |

## Server side (Prometheus, same window)

| Metric | Value |
|---|---|
| Requests/s (server) | 40.26 |
| Server latency p50 / p95 / p99 (ms, histogram buckets) | 5.4 / 13.3 / 26.4 |
| HTTP statuses | 200: 10296, 201: 977 |
| Process CPU avg / max (% of the container's CPUs) | 11.7 / 30.7 |
| Requests in flight, time-averaged (Little's Law) | 0.265 |
| Heap used max (MB, of 512) | 343.6 |
| GC (G1, from gc.log): pauses / total / max (ms) / full GCs | 11 / 667.5 / 154.4 / 0 |
| JVM live threads max | 41 |
| Thread states max | blocked: 0, new: 0, runnable: 12, terminated: 0, timed-waiting: 9, waiting: 22 |
| Tomcat threads busy max, 5 s samples / current max (of 200) | 2 / 10 |
| Hikari connections in use, time-averaged (Little's Law, of 10) | 0.205 |
| Hikari active, 5 s samples: avg / max | 0.18 / 2 |
| Hikari pending max | 0 |
| Hikari acquire mean / p99 / max (ms) | 0.005 / 0.99 / 9.32 |
| Hikari connection hold mean / p99 / max (ms) | 5.04 / 21.88 / 321.0 |
| Hikari timeouts | 0 |

## Containers (docker stats, 5 s samples; 100 % = one CPU)

| Container | CPU avg % | CPU max % | Memory (last) | Samples |
|---|---|---|---|---|
| 29-app-1 | 20.2 | 54.1 | 682.1MiB | 35 |
| 29-k6-run-f2ed771afa0b | 6.5 | 29.2 | 149.5MiB | 35 |
| 29-postgres-1 | 11.0 | 20.2 | 401.7MiB | 35 |
| 29-prometheus-1 | 0.3 | 0.8 | 28.92MiB | 35 |

## PostgreSQL (5 s samples, max in window)

Connections active 2 · idle 10 · idle in transaction 1 · waiting locks 0 · total 10 (49 samples). Invariant violations: 0. Statement statistics: `db-stats.txt`.
