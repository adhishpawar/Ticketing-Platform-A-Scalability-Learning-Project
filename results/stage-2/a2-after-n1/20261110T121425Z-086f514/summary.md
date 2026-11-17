# Run 20261110T121425Z-086f514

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
| 3015 | 4.94 | 4.99 | 0.990 | 10.3 | 8.8 | 14.4 | 17.2 | 43.5 | 247.3 | 0 |

| Endpoint | Samples | Mean | p50 | p95 | p99 | Max (ms) |
|---|---|---|---|---|---|---|
| `GET /api/bookings/{reference}` | 63 | 11.0 | 6.7 | 13.0 | 107.6 | 221.5 |
| `GET /api/events` | 1358 | 11.7 | 9.7 | 18.6 | 38.7 | 247.3 |
| `GET /api/events/{id}` | 883 | 6.3 | 4.9 | 9.4 | 16.1 | 193.7 |
| `GET /api/venues/{id}/events` | 460 | 11.4 | 9.1 | 17.6 | 52.6 | 199.6 |
| `POST /api/events/{id}/bookings` | 251 | 14.4 | 11.9 | 20.6 | 53.6 | 225.1 |

## Server side (Prometheus, same window)

| Metric | Value |
|---|---|
| Requests/s (server) | 4.94 |
| Server latency p50 / p95 / p99 (ms, histogram buckets) | 7.9 / 15.4 / 33.0 |
| HTTP statuses | 200: 2626, 201: 241 |
| Process CPU avg / max (% of the container's CPUs) | 3.7 / 18.7 |
| Requests in flight, time-averaged (Little's Law) | 0.044 |
| Heap used max (MB, of 512) | 300.6 |
| GC (G1, from gc.log): pauses / total / max (ms) / full GCs | 6 / 1048.2 / 383.7 / 0 |
| JVM live threads max | 41 |
| Thread states max | blocked: 0, new: 0, runnable: 12, terminated: 0, timed-waiting: 9, waiting: 22 |
| Tomcat threads busy max, 5 s samples / current max (of 200) | 1 / 10 |
| Hikari connections in use, time-averaged (Little's Law, of 10) | 0.032 |
| Hikari active, 5 s samples: avg / max | 0.07 / 1 |
| Hikari pending max | 0 |
| Hikari acquire mean / p99 / max (ms) | 0.155 / 1.00 / 6.11 |
| Hikari connection hold mean / p99 / max (ms) | 5.91 / 22.67 / 200.0 |
| Hikari timeouts | 0 |

## Containers (docker stats, 5 s samples; 100 % = one CPU)

| Container | CPU avg % | CPU max % | Memory (last) | Samples |
|---|---|---|---|---|
| 29-app-1 | 6.8 | 23.9 | 717.2MiB | 75 |
| 29-k6-run-ebe9814a6935 | 1.1 | 2.8 | 33.56MiB | 75 |
| 29-postgres-1 | 2.7 | 8.1 | 329.3MiB | 75 |
| 29-prometheus-1 | 0.4 | 8.2 | 39.46MiB | 75 |

## PostgreSQL (5 s samples, max in window)

Connections active 1 · idle 10 · idle in transaction 1 · waiting locks 0 · total 10 (102 samples). Invariant violations: 0. Statement statistics: `db-stats.txt`.
