# Run 20261101T090514Z-8d659fd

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
| 2998 | 4.92 | 4.99 | 0.985 | 18.6 | 18.2 | 31.8 | 38.6 | 73.3 | 270.2 | 0 |

| Endpoint | Samples | Mean | p50 | p95 | p99 | Max (ms) |
|---|---|---|---|---|---|---|
| `GET /api/bookings/{reference}` | 62 | 7.3 | 5.9 | 12.5 | 31.8 | 47.7 |
| `GET /api/events` | 1348 | 25.9 | 21.9 | 44.2 | 81.4 | 270.2 |
| `GET /api/events/{id}` | 877 | 6.4 | 5.1 | 12.1 | 20.5 | 129.5 |
| `GET /api/venues/{id}/events` | 461 | 23.6 | 21.1 | 42.0 | 89.5 | 197.2 |
| `POST /api/events/{id}/bookings` | 250 | 15.4 | 12.9 | 34.1 | 48.6 | 72.5 |

## Server side (Prometheus, same window)

| Metric | Value |
|---|---|
| Requests/s (server) | 4.92 |
| Server latency p50 / p95 / p99 (ms, histogram buckets) | 17.1 / 36.8 / 74.0 |
| HTTP statuses | 200: 2613, 201: 238 |
| Process CPU avg / max (% of the container's CPUs) | 4.3 / 11.2 |
| Requests in flight, time-averaged (Little's Law) | 0.084 |
| Heap used max (MB, of 512) | 335.5 |
| GC (G1, from gc.log): pauses / total / max (ms) / full GCs | 4 / 509.3 / 179.2 / 0 |
| JVM live threads max | 41 |
| Thread states max | blocked: 0, new: 0, runnable: 13, terminated: 0, timed-waiting: 9, waiting: 22 |
| Tomcat threads busy max, 5 s samples / current max (of 200) | 3 / 10 |
| Hikari connections in use, time-averaged (Little's Law, of 10) | 0.071 |
| Hikari active, 5 s samples: avg / max | 0.08 / 3 |
| Hikari pending max | 0 |
| Hikari acquire mean / p99 / max (ms) | 0.181 / 1.11 / 10.79 |
| Hikari connection hold mean / p99 / max (ms) | 13.31 / 59.94 / 266.0 |
| Hikari timeouts | 0 |

## Containers (docker stats, 5 s samples; 100 % = one CPU)

| Container | CPU avg % | CPU max % | Memory (last) | Samples |
|---|---|---|---|---|
| 29-app-1 | 9.2 | 51.8 | 659.5MiB | 74 |
| 29-k6-run-78e02b7348cf | 23.8 | 64.8 | 64.05MiB | 74 |
| 29-postgres-1 | 3.8 | 11.4 | 348MiB | 74 |
| 29-prometheus-1 | 0.3 | 1.9 | 72.93MiB | 74 |

## PostgreSQL (5 s samples, max in window)

Connections active 0 · idle 10 · idle in transaction 1 · waiting locks 0 · total 10 (100 samples). Invariant violations: 0. Statement statistics: `db-stats.txt`.
