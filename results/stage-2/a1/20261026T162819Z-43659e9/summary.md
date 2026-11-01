# Run 20261026T162819Z-43659e9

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
| 3092 | 5.11 | 5.00 | 1.023 | 9.9 | 10.5 | 14.5 | 16.3 | 22.8 | 204.1 | 0 |

| Endpoint | Samples | Mean | p50 | p95 | p99 | Max (ms) |
|---|---|---|---|---|---|---|
| `GET /api/events` | 1863 | 12.7 | 11.6 | 17.5 | 25.1 | 204.1 |
| `GET /api/events/{id}` | 912 | 4.5 | 4.0 | 6.5 | 9.6 | 132.7 |
| `POST /api/events/{id}/bookings` | 258 | 10.2 | 9.5 | 14.8 | 17.5 | 23.4 |
| `GET /api/bookings/{reference}` | 59 | 5.0 | 4.6 | 6.9 | 9.9 | 10.1 |

## Server side (Prometheus, same window)

| Metric | Value |
|---|---|
| Requests/s (server) | 5.11 |
| Server latency p50 / p95 / p99 (ms, histogram buckets) | 9.5 / 15.1 / 21.1 |
| HTTP statuses | 200: 2717, 201: 248 |
| Process CPU avg / max (% of the container's CPUs) | 3.0 / 7.4 |
| Requests in flight, time-averaged (Little's Law) | 0.045 |
| Heap used max (MB, of 512) | 328.3 |
| GC (G1, from gc.log): pauses / total / max (ms) / full GCs | 3 / 412.6 / 166.8 / 0 |
| JVM live threads max | 41 |
| Thread states max | blocked: 0, new: 0, runnable: 11, terminated: 0, timed-waiting: 9, waiting: 22 |
| Tomcat threads busy max, 5 s samples / current max (of 200) | 1 / 10 |
| Hikari connections in use, time-averaged (Little's Law, of 10) | 0.034 |
| Hikari active, 5 s samples: avg / max | 0.03 / 1 |
| Hikari pending max | 0 |
| Hikari acquire mean / p99 / max (ms) | 0.115 / 0.99 / 2.37 |
| Hikari connection hold mean / p99 / max (ms) | 6.18 / 16.12 / 201.0 |
| Hikari timeouts | 0 |

## Containers (docker stats, 5 s samples; 100 % = one CPU)

| Container | CPU avg % | CPU max % | Memory (last) | Samples |
|---|---|---|---|---|
| 29-app-1 | 5.3 | 19.8 | 660.9MiB | 74 |
| 29-k6-run-2c90804d6791 | 1.2 | 2.1 | 32.19MiB | 74 |
| 29-postgres-1 | 2.5 | 7.7 | 155.8MiB | 74 |
| 29-prometheus-1 | 0.3 | 0.8 | 39.75MiB | 74 |

## PostgreSQL (5 s samples, max in window)

Connections active 0 · idle 10 · idle in transaction 1 · waiting locks 0 · total 10 (102 samples). Invariant violations: 0. Statement statistics: `db-stats.txt`.
