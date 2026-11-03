# Run 20261101T134241Z-8d659fd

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
| 6154 | 19.97 | 19.93 | 1.002 | 35.4 | 24.5 | 54.9 | 86.8 | 335.2 | 1375.6 | 0 |

| Endpoint | Samples | Mean | p50 | p95 | p99 | Max (ms) |
|---|---|---|---|---|---|---|
| `GET /api/bookings/{reference}` | 146 | 14.8 | 9.6 | 27.1 | 138.6 | 214.4 |
| `GET /api/events` | 2725 | 50.7 | 34.1 | 117.9 | 433.0 | 1375.6 |
| `GET /api/events/{id}` | 1858 | 11.3 | 5.9 | 23.2 | 119.7 | 862.8 |
| `GET /api/venues/{id}/events` | 895 | 46.6 | 29.6 | 122.6 | 390.8 | 1296.1 |
| `POST /api/events/{id}/bookings` | 530 | 27.5 | 15.2 | 57.7 | 376.4 | 639.1 |

## Server side (Prometheus, same window)

| Metric | Value |
|---|---|
| Requests/s (server) | 19.97 |
| Server latency p50 / p95 / p99 (ms, histogram buckets) | 23.7 / 85.0 / 285.8 |
| HTTP statuses | 200: 5108, 201: 485 |
| Process CPU avg / max (% of the container's CPUs) | 23.7 / 91.4 |
| Requests in flight, time-averaged (Little's Law) | 0.639 |
| Heap used max (MB, of 512) | 344.2 |
| GC (G1, from gc.log): pauses / total / max (ms) / full GCs | 11 / 1938.8 / 1021.1 / 0 |
| JVM live threads max | 54 |
| Thread states max | blocked: 0, new: 0, runnable: 16, terminated: 0, timed-waiting: 31, waiting: 12 |
| Tomcat threads busy max, 5 s samples / current max (of 200) | 6 / 22 |
| Hikari connections in use, time-averaged (Little's Law, of 10) | 0.562 |
| Hikari active, 5 s samples: avg / max | 0.88 / 7 |
| Hikari pending max | 0 |
| Hikari acquire mean / p99 / max (ms) | 0.681 / 5.78 / 205.52 |
| Hikari connection hold mean / p99 / max (ms) | 27.62 / 240.50 / 1093.0 |
| Hikari timeouts | 0 |

## Containers (docker stats, 5 s samples; 100 % = one CPU)

| Container | CPU avg % | CPU max % | Memory (last) | Samples |
|---|---|---|---|---|
| 29-app-1 | 48.9 | 274.5 | 686.5MiB | 35 |
| 29-k6-run-7642d26662f3 | 8.5 | 79.0 | 83.19MiB | 35 |
| 29-postgres-1 | 23.2 | 181.3 | 352.2MiB | 35 |
| 29-prometheus-1 | 0.4 | 0.8 | 49.22MiB | 35 |

## PostgreSQL (5 s samples, max in window)

Connections active 1 · idle 10 · idle in transaction 4 · waiting locks 0 · total 10 (45 samples). Invariant violations: 0. Statement statistics: `db-stats.txt`.
