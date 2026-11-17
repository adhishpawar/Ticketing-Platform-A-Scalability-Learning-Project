# Run 20261110T114423Z-086f514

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
| 3080 | 9.98 | 9.97 | 1.000 | 28.2 | 10.9 | 38.1 | 89.2 | 400.9 | 1325.6 | 0 |

| Endpoint | Samples | Mean | p50 | p95 | p99 | Max (ms) |
|---|---|---|---|---|---|---|
| `GET /api/bookings/{reference}` | 76 | 48.7 | 8.9 | 216.2 | 597.3 | 1172.3 |
| `GET /api/events` | 1405 | 30.7 | 12.1 | 97.4 | 381.8 | 1325.6 |
| `GET /api/events/{id}` | 900 | 16.1 | 6.2 | 39.8 | 212.5 | 1014.9 |
| `GET /api/venues/{id}/events` | 438 | 34.9 | 12.2 | 89.2 | 469.6 | 1292.3 |
| `POST /api/events/{id}/bookings` | 261 | 38.8 | 15.0 | 153.8 | 428.1 | 747.4 |

## Server side (Prometheus, same window)

| Metric | Value |
|---|---|
| Requests/s (server) | 9.98 |
| Server latency p50 / p95 / p99 (ms, histogram buckets) | 9.3 / 41.5 / 199.7 |
| HTTP statuses | 200: 2560, 201: 233 |
| Process CPU avg / max (% of the container's CPUs) | 10.4 / 68.7 |
| Requests in flight, time-averaged (Little's Law) | 0.171 |
| Heap used max (MB, of 512) | 274.3 |
| GC (G1, from gc.log): pauses / total / max (ms) / full GCs | 6 / 591.3 / 216.6 / 0 |
| JVM live threads max | 41 |
| Thread states max | blocked: 0, new: 0, runnable: 12, terminated: 0, timed-waiting: 9, waiting: 22 |
| Tomcat threads busy max, 5 s samples / current max (of 200) | 1 / 10 |
| Hikari connections in use, time-averaged (Little's Law, of 10) | 0.127 |
| Hikari active, 5 s samples: avg / max | 0.14 / 1 |
| Hikari pending max | 0 |
| Hikari acquire mean / p99 / max (ms) | 0.295 / 2.75 / 62.22 |
| Hikari connection hold mean / p99 / max (ms) | 12.27 / 163.16 / 848.0 |
| Hikari timeouts | 0 |

## Containers (docker stats, 5 s samples; 100 % = one CPU)

| Container | CPU avg % | CPU max % | Memory (last) | Samples |
|---|---|---|---|---|
| 29-app-1 | 19.4 | 66.9 | 620.1MiB | 35 |
| 29-k6-run-839286d0b27c | 2.7 | 14.2 | 47.64MiB | 35 |
| 29-postgres-1 | 6.4 | 30.3 | 355MiB | 35 |
| 29-prometheus-1 | 0.7 | 10.6 | 30.21MiB | 35 |

## PostgreSQL (5 s samples, max in window)

Connections active 1 · idle 10 · idle in transaction 1 · waiting locks 0 · total 10 (48 samples). Invariant violations: 0. Statement statistics: `db-stats.txt`.
