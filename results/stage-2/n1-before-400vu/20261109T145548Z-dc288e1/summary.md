# Run 20261109T145548Z-dc288e1

Mode: baseline · commit `dc288e1305` · analysis window 280 s of steady state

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
| 12346 | 39.79 | 39.80 | 1.000 | 49.3 | 21.6 | 57.9 | 103.5 | 991.8 | 4653.8 | 0 |

| Endpoint | Samples | Mean | p50 | p95 | p99 | Max (ms) |
|---|---|---|---|---|---|---|
| `GET /api/bookings/{reference}` | 268 | 44.0 | 7.1 | 61.4 | 1168.5 | 3060.8 |
| `GET /api/events` | 5479 | 63.1 | 31.1 | 125.1 | 1036.2 | 4653.8 |
| `GET /api/events/{id}` | 3751 | 30.6 | 5.4 | 36.2 | 1003.7 | 4355.2 |
| `GET /api/venues/{id}/events` | 1801 | 51.1 | 26.2 | 120.2 | 483.0 | 4112.3 |
| `POST /api/events/{id}/bookings` | 1047 | 42.6 | 13.4 | 90.9 | 703.6 | 2871.4 |

## Server side (Prometheus, same window)

| Metric | Value |
|---|---|
| Requests/s (server) | 39.79 |
| Server latency p50 / p95 / p99 (ms, histogram buckets) | 20.1 / 87.9 / 421.9 |
| HTTP statuses | 200: 10183, 201: 958 |
| Process CPU avg / max (% of the container's CPUs) | 35.3 / 100.0 |
| Requests in flight, time-averaged (Little's Law) | 1.428 |
| Heap used max (MB, of 512) | 355.6 |
| GC (G1, from gc.log): pauses / total / max (ms) / full GCs | 17 / 1767.4 / 172.7 / 0 |
| JVM live threads max | 114 |
| Thread states max | blocked: 1, new: 0, runnable: 22, terminated: 0, timed-waiting: 91, waiting: 12 |
| Tomcat threads busy max, 5 s samples / current max (of 200) | 70 / 82 |
| Hikari connections in use, time-averaged (Little's Law, of 10) | 1.047 |
| Hikari active, 5 s samples: avg / max | 1.27 / 10 |
| Hikari pending max | 56 |
| Hikari acquire mean / p99 / max (ms) | 6.834 / 286.75 / 1249.01 |
| Hikari connection hold mean / p99 / max (ms) | 26.05 / 195.60 / 4650.0 |
| Hikari timeouts | 0 |

## Containers (docker stats, 5 s samples; 100 % = one CPU)

| Container | CPU avg % | CPU max % | Memory (last) | Samples |
|---|---|---|---|---|
| 29-app-1 | 65.5 | 154.2 | 728.8MiB | 35 |
| 29-k6-run-cd50c8ceeac0 | 16.3 | 90.7 | 149.3MiB | 35 |
| 29-postgres-1 | 29.9 | 70.2 | 390.5MiB | 35 |
| 29-prometheus-1 | 0.6 | 2.9 | 29.3MiB | 35 |

## PostgreSQL (5 s samples, max in window)

Connections active 1 · idle 10 · idle in transaction 10 · waiting locks 0 · total 10 (44 samples). Invariant violations: 0. Statement statistics: `db-stats.txt`.
