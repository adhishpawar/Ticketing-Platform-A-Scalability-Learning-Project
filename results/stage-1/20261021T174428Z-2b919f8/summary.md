# Run 20261021T174428Z-2b919f8

Mode: baseline · commit `2b919f8c1c` · analysis window 580 s of steady state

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
| 3089 | 5.11 | 5.00 | 1.023 | 5.6 | 4.7 | 8.7 | 10.2 | 14.2 | 207.0 | 0 |

| Endpoint | Samples | Mean | p50 | p95 | p99 | Max (ms) |
|---|---|---|---|---|---|---|
| `GET /api/events` | 1855 | 5.9 | 5.0 | 8.7 | 11.9 | 207.0 |
| `GET /api/events/{id}` | 915 | 3.8 | 3.3 | 5.3 | 7.2 | 157.0 |
| `POST /api/events/{id}/bookings` | 257 | 10.4 | 9.9 | 14.6 | 18.8 | 22.7 |
| `GET /api/bookings/{reference}` | 62 | 4.9 | 4.1 | 7.2 | 19.0 | 29.3 |

## Server side (Prometheus, same window)

| Metric | Value |
|---|---|
| Requests/s (server) | 5.11 |
| Server latency p50 / p95 / p99 (ms, histogram buckets) | 3.7 / 9.4 / 12.8 |
| HTTP statuses | 200: 2714, 201: 251 |
| Process CPU avg / max (% of the container's CPUs) | 2.5 / 9.7 |
| Requests in flight, time-averaged (Little's Law) | 0.023 |
| Heap used max (MB, of 512) | 328.8 |
| GC (G1, from gc.log): pauses / total / max (ms) / full GCs | 2 / 341.2 / 193.7 / 0 |
| JVM live threads max | 41 |
| Thread states max | blocked: 0, new: 0, runnable: 11, terminated: 0, timed-waiting: 9, waiting: 22 |
| Tomcat threads busy max, 5 s samples / current max (of 200) | 1 / 10 |
| Hikari connections in use, time-averaged (Little's Law, of 10) | 0.012 |
| Hikari active, 5 s samples: avg / max | 0.03 / 1 |
| Hikari pending max | 0 |
| Hikari acquire mean / p99 / max (ms) | 0.106 / 1.00 / 5.46 |
| Hikari connection hold mean / p99 / max (ms) | 2.13 / 8.30 / 204.0 |
| Hikari timeouts | 0 |

## Containers (docker stats, 5 s samples; 100 % = one CPU)

| Container | CPU avg % | CPU max % | Memory (last) | Samples |
|---|---|---|---|---|
| 29-app-1 | 5.5 | 40.4 | 637.6MiB | 77 |
| 29-k6-run-22c93c1c49c9 | 0.9 | 1.5 | 30.15MiB | 77 |
| 29-postgres-1 | 1.5 | 6.1 | 173.8MiB | 77 |
| 29-prometheus-1 | 0.3 | 0.9 | 41.75MiB | 77 |

## PostgreSQL (5 s samples, max in window)

Connections active 1 · idle 10 · idle in transaction 1 · waiting locks 0 · total 10 (102 samples). Invariant violations: 0. Statement statistics: `db-stats.txt`.
