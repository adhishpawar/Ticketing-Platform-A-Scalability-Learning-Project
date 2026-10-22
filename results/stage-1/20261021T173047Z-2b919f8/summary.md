# Run 20261021T173047Z-2b919f8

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
| 3094 | 5.12 | 5.00 | 1.024 | 5.2 | 4.5 | 7.8 | 8.9 | 12.5 | 166.7 | 0 |

| Endpoint | Samples | Mean | p50 | p95 | p99 | Max (ms) |
|---|---|---|---|---|---|---|
| `GET /api/events` | 1856 | 5.6 | 4.8 | 8.0 | 11.8 | 166.7 |
| `GET /api/events/{id}` | 909 | 3.4 | 3.2 | 5.1 | 7.2 | 9.3 |
| `POST /api/events/{id}/bookings` | 265 | 9.5 | 8.4 | 13.0 | 16.3 | 138.0 |
| `GET /api/bookings/{reference}` | 64 | 4.3 | 4.1 | 6.4 | 8.5 | 8.7 |

## Server side (Prometheus, same window)

| Metric | Value |
|---|---|
| Requests/s (server) | 5.12 |
| Server latency p50 / p95 / p99 (ms, histogram buckets) | 3.6 / 8.0 / 11.1 |
| HTTP statuses | 200: 2717, 201: 252 |
| Process CPU avg / max (% of the container's CPUs) | 2.4 / 12.1 |
| Requests in flight, time-averaged (Little's Law) | 0.021 |
| Heap used max (MB, of 512) | 327.0 |
| GC (G1, from gc.log): pauses / total / max (ms) / full GCs | 2 / 286.5 / 155.8 / 0 |
| JVM live threads max | 41 |
| Thread states max | blocked: 0, new: 0, runnable: 11, terminated: 0, timed-waiting: 9, waiting: 22 |
| Tomcat threads busy max, 5 s samples / current max (of 200) | 1 / 10 |
| Hikari connections in use, time-averaged (Little's Law, of 10) | 0.011 |
| Hikari active, 5 s samples: avg / max | 0.03 / 1 |
| Hikari pending max | 0 |
| Hikari acquire mean / p99 / max (ms) | 0.101 / 0.99 / 6.55 |
| Hikari connection hold mean / p99 / max (ms) | 1.97 / 7.60 / 164.0 |
| Hikari timeouts | 0 |

## Containers (docker stats, 5 s samples; 100 % = one CPU)

| Container | CPU avg % | CPU max % | Memory (last) | Samples |
|---|---|---|---|---|
| 29-app-1 | 4.0 | 23.7 | 637.7MiB | 77 |
| 29-k6-run-df8ebb096566 | 1.0 | 2.6 | 29.81MiB | 77 |
| 29-postgres-1 | 1.5 | 7.0 | 172.9MiB | 77 |
| 29-prometheus-1 | 0.3 | 0.9 | 41.13MiB | 77 |

## PostgreSQL (5 s samples, max in window)

Connections active 0 · idle 10 · idle in transaction 1 · waiting locks 0 · total 10 (103 samples). Invariant violations: 0. Statement statistics: `db-stats.txt`.
