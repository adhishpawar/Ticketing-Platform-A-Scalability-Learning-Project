# Run 20261110T125045Z-086f514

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
| 3003 | 4.93 | 4.99 | 0.988 | 15.9 | 13.2 | 23.6 | 31.3 | 73.1 | 422.4 | 0 |

| Endpoint | Samples | Mean | p50 | p95 | p99 | Max (ms) |
|---|---|---|---|---|---|---|
| `GET /api/bookings/{reference}` | 63 | 16.1 | 10.3 | 31.0 | 136.1 | 192.2 |
| `GET /api/events` | 1346 | 17.8 | 14.9 | 32.9 | 67.8 | 143.6 |
| `GET /api/events/{id}` | 881 | 9.4 | 7.4 | 19.9 | 38.0 | 157.5 |
| `GET /api/venues/{id}/events` | 465 | 18.1 | 14.2 | 34.2 | 63.1 | 422.4 |
| `POST /api/events/{id}/bookings` | 248 | 24.3 | 16.4 | 72.2 | 158.2 | 220.6 |

## Server side (Prometheus, same window)

| Metric | Value |
|---|---|
| Requests/s (server) | 4.93 |
| Server latency p50 / p95 / p99 (ms, histogram buckets) | 11.8 / 27.7 / 63.0 |
| HTTP statuses | 200: 2626, 201: 236 |
| Process CPU avg / max (% of the container's CPUs) | 5.5 / 17.1 |
| Requests in flight, time-averaged (Little's Law) | 0.069 |
| Heap used max (MB, of 512) | 345.1 |
| GC (G1, from gc.log): pauses / total / max (ms) / full GCs | 3 / 339.4 / 141.3 / 0 |
| JVM live threads max | 41 |
| Thread states max | blocked: 0, new: 0, runnable: 11, terminated: 0, timed-waiting: 9, waiting: 22 |
| Tomcat threads busy max, 5 s samples / current max (of 200) | 1 / 10 |
| Hikari connections in use, time-averaged (Little's Law, of 10) | 0.051 |
| Hikari active, 5 s samples: avg / max | 0.00 / 0 |
| Hikari pending max | 0 |
| Hikari acquire mean / p99 / max (ms) | 0.262 / 1.94 / 35.11 |
| Hikari connection hold mean / p99 / max (ms) | 9.66 / 45.15 / 418.0 |
| Hikari timeouts | 0 |

## Containers (docker stats, 5 s samples; 100 % = one CPU)

| Container | CPU avg % | CPU max % | Memory (last) | Samples |
|---|---|---|---|---|
| 29-app-1 | 11.7 | 58.6 | 692.5MiB | 73 |
| 29-k6-run-d4fa089e6549 | 1.5 | 4.1 | 38.5MiB | 73 |
| 29-postgres-1 | 2.7 | 10.2 | 375.8MiB | 73 |
| 29-prometheus-1 | 0.4 | 2.0 | 61.36MiB | 73 |

## PostgreSQL (5 s samples, max in window)

Connections active 0 · idle 10 · idle in transaction 1 · waiting locks 0 · total 10 (99 samples). Invariant violations: 0. Statement statistics: `db-stats.txt`.
