# Run 20261021T171647Z-2b919f8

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
| 3087 | 5.09 | 5.00 | 1.018 | 5.4 | 4.5 | 8.4 | 10.2 | 15.6 | 103.0 | 0 |

| Endpoint | Samples | Mean | p50 | p95 | p99 | Max (ms) |
|---|---|---|---|---|---|---|
| `GET /api/events` | 1860 | 5.6 | 4.9 | 9.7 | 15.4 | 103.0 |
| `GET /api/events/{id}` | 906 | 3.7 | 3.2 | 6.0 | 10.0 | 47.4 |
| `POST /api/events/{id}/bookings` | 261 | 9.6 | 8.5 | 14.9 | 25.0 | 48.6 |
| `GET /api/bookings/{reference}` | 60 | 4.6 | 4.0 | 8.5 | 9.2 | 9.7 |

## Server side (Prometheus, same window)

| Metric | Value |
|---|---|
| Requests/s (server) | 5.09 |
| Server latency p50 / p95 / p99 (ms, histogram buckets) | 3.6 / 8.4 / 12.1 |
| HTTP statuses | 200: 2698, 201: 251 |
| Process CPU avg / max (% of the container's CPUs) | 2.5 / 9.5 |
| Requests in flight, time-averaged (Little's Law) | 0.021 |
| Heap used max (MB, of 512) | 346.5 |
| GC (G1, from gc.log): pauses / total / max (ms) / full GCs | 1 / 42.5 / 42.5 / 0 |
| JVM live threads max | 41 |
| Thread states max | blocked: 0, new: 0, runnable: 11, terminated: 0, timed-waiting: 9, waiting: 22 |
| Tomcat threads busy max, 5 s samples / current max (of 200) | 1 / 10 |
| Hikari connections in use, time-averaged (Little's Law, of 10) | 0.011 |
| Hikari active, 5 s samples: avg / max | 0.00 / 0 |
| Hikari pending max | 0 |
| Hikari acquire mean / p99 / max (ms) | 0.142 / 1.00 / 48.08 |
| Hikari connection hold mean / p99 / max (ms) | 1.95 / 7.96 / 276.0 |
| Hikari timeouts | 0 |

## Containers (docker stats, 5 s samples; 100 % = one CPU)

| Container | CPU avg % | CPU max % | Memory (last) | Samples |
|---|---|---|---|---|
| 29-app-1 | 4.9 | 33.8 | 652.3MiB | 77 |
| 29-k6-run-94a52d4d17a5 | 0.9 | 2.0 | 29.95MiB | 77 |
| 29-postgres-1 | 1.6 | 6.3 | 173.9MiB | 77 |
| 29-prometheus-1 | 0.2 | 0.5 | 39.89MiB | 77 |

## PostgreSQL (5 s samples, max in window)

Connections active 0 · idle 10 · idle in transaction 1 · waiting locks 0 · total 10 (102 samples). Invariant violations: 0. Statement statistics: `db-stats.txt`.
