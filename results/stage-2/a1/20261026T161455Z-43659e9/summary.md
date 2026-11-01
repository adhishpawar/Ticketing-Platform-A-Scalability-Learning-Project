# Run 20261026T161455Z-43659e9

Mode: baseline · commit `43659e9f71` · analysis window 580 s of steady state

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
| 3081 | 5.08 | 5.00 | 1.017 | 9.4 | 10.0 | 14.1 | 16.5 | 21.3 | 122.4 | 0 |

| Endpoint | Samples | Mean | p50 | p95 | p99 | Max (ms) |
|---|---|---|---|---|---|---|
| `GET /api/events` | 1849 | 12.1 | 11.1 | 17.8 | 23.2 | 122.4 |
| `GET /api/events/{id}` | 917 | 4.2 | 3.8 | 6.4 | 8.5 | 83.9 |
| `POST /api/events/{id}/bookings` | 255 | 9.8 | 9.4 | 13.9 | 16.9 | 19.2 |
| `GET /api/bookings/{reference}` | 60 | 5.0 | 4.6 | 7.7 | 9.7 | 10.8 |

## Server side (Prometheus, same window)

| Metric | Value |
|---|---|
| Requests/s (server) | 5.08 |
| Server latency p50 / p95 / p99 (ms, histogram buckets) | 9.1 / 15.2 / 21.1 |
| HTTP statuses | 200: 2699, 201: 246 |
| Process CPU avg / max (% of the container's CPUs) | 2.9 / 12.7 |
| Requests in flight, time-averaged (Little's Law) | 0.043 |
| Heap used max (MB, of 512) | 334.5 |
| GC (G1, from gc.log): pauses / total / max (ms) / full GCs | 5 / 524.2 / 279.8 / 0 |
| JVM live threads max | 41 |
| Thread states max | blocked: 0, new: 0, runnable: 11, terminated: 0, timed-waiting: 9, waiting: 22 |
| Tomcat threads busy max, 5 s samples / current max (of 200) | 1 / 10 |
| Hikari connections in use, time-averaged (Little's Law, of 10) | 0.032 |
| Hikari active, 5 s samples: avg / max | 0.05 / 2 |
| Hikari pending max | 0 |
| Hikari acquire mean / p99 / max (ms) | 0.128 / 1.00 / 4.24 |
| Hikari connection hold mean / p99 / max (ms) | 5.94 / 16.65 / 120.0 |
| Hikari timeouts | 0 |

## Containers (docker stats, 5 s samples; 100 % = one CPU)

| Container | CPU avg % | CPU max % | Memory (last) | Samples |
|---|---|---|---|---|
| 29-app-1 | 5.1 | 11.6 | 655.6MiB | 74 |
| 29-k6-run-946b4c9c8bce | 1.1 | 2.8 | 31.65MiB | 74 |
| 29-postgres-1 | 2.4 | 7.5 | 155.4MiB | 74 |
| 29-prometheus-1 | 0.3 | 0.9 | 39.15MiB | 74 |

## PostgreSQL (5 s samples, max in window)

Connections active 0 · idle 10 · idle in transaction 2 · waiting locks 0 · total 10 (102 samples). Invariant violations: 0. Statement statistics: `db-stats.txt`.
