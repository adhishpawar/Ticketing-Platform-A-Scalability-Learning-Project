# Run 20261101T135144Z-8d659fd

Mode: baseline · commit `8d659fdf40` · analysis window 280 s of steady state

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
| 12447 | 40.08 | 39.73 | 1.009 | 68.1 | 23.9 | 71.8 | 139.1 | 1710.4 | 4009.5 | 0 |

| Endpoint | Samples | Mean | p50 | p95 | p99 | Max (ms) |
|---|---|---|---|---|---|---|
| `GET /api/bookings/{reference}` | 271 | 48.2 | 7.6 | 30.7 | 974.0 | 4009.5 |
| `GET /api/events` | 5513 | 93.4 | 33.1 | 198.2 | 1977.7 | 3912.1 |
| `GET /api/events/{id}` | 3774 | 35.7 | 5.4 | 35.8 | 1356.9 | 3109.9 |
| `GET /api/venues/{id}/events` | 1811 | 73.7 | 28.3 | 150.0 | 1628.8 | 2536.4 |
| `POST /api/events/{id}/bookings` | 1078 | 47.8 | 13.1 | 100.7 | 1175.3 | 2033.3 |

## Server side (Prometheus, same window)

| Metric | Value |
|---|---|
| Requests/s (server) | 40.08 |
| Server latency p50 / p95 / p99 (ms, histogram buckets) | 22.5 / 145.1 / 1660.4 |
| HTTP statuses | 200: 10236, 201: 987 |
| Process CPU avg / max (% of the container's CPUs) | 35.9 / 100.0 |
| Requests in flight, time-averaged (Little's Law) | 2.762 |
| Heap used max (MB, of 512) | 344.5 |
| GC (G1, from gc.log): pauses / total / max (ms) / full GCs | 18 / 1246.6 / 375.5 / 0 |
| JVM live threads max | 112 |
| Thread states max | blocked: 1, new: 0, runnable: 20, terminated: 0, timed-waiting: 90, waiting: 12 |
| Tomcat threads busy max, 5 s samples / current max (of 200) | 66 / 80 |
| Hikari connections in use, time-averaged (Little's Law, of 10) | 1.363 |
| Hikari active, 5 s samples: avg / max | 1.34 / 10 |
| Hikari pending max | 55 |
| Hikari acquire mean / p99 / max (ms) | 31.194 / 1386.12 / 3545.62 |
| Hikari connection hold mean / p99 / max (ms) | 33.67 / 389.02 / 1151.0 |
| Hikari timeouts | 0 |

## Containers (docker stats, 5 s samples; 100 % = one CPU)

| Container | CPU avg % | CPU max % | Memory (last) | Samples |
|---|---|---|---|---|
| 29-app-1 | 70.9 | 189.1 | 729.1MiB | 35 |
| 29-k6-run-371a57476aee | 10.0 | 29.1 | 150.1MiB | 35 |
| 29-postgres-1 | 38.4 | 119.7 | 352.5MiB | 35 |
| 29-prometheus-1 | 0.4 | 0.9 | 49.49MiB | 35 |

## PostgreSQL (5 s samples, max in window)

Connections active 2 · idle 10 · idle in transaction 10 · waiting locks 0 · total 10 (45 samples). Invariant violations: 0. Statement statistics: `db-stats.txt`.
