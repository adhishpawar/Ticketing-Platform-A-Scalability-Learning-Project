# Run 20261101T133342Z-8d659fd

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
| 3058 | 9.94 | 9.83 | 1.011 | 177.6 | 24.5 | 322.0 | 872.8 | 3255.7 | 6531.5 | 0 |

| Endpoint | Samples | Mean | p50 | p95 | p99 | Max (ms) |
|---|---|---|---|---|---|---|
| `GET /api/bookings/{reference}` | 77 | 69.0 | 8.1 | 169.3 | 1536.3 | 2716.2 |
| `GET /api/events` | 1388 | 238.0 | 31.6 | 1412.1 | 3891.3 | 6531.5 |
| `GET /api/events/{id}` | 896 | 95.0 | 6.3 | 370.0 | 2297.7 | 4104.6 |
| `GET /api/venues/{id}/events` | 430 | 177.0 | 29.2 | 848.8 | 2809.5 | 3694.6 |
| `POST /api/events/{id}/bookings` | 267 | 172.4 | 16.0 | 836.3 | 2593.3 | 4957.9 |

## Server side (Prometheus, same window)

| Metric | Value |
|---|---|
| Requests/s (server) | 9.94 |
| Server latency p50 / p95 / p99 (ms, histogram buckets) | 22.2 / 727.2 / 3256.0 |
| HTTP statuses | 200: 2545, 201: 237 |
| Process CPU avg / max (% of the container's CPUs) | 23.9 / 100.0 |
| Requests in flight, time-averaged (Little's Law) | 1.574 |
| Heap used max (MB, of 512) | 336.1 |
| GC (G1, from gc.log): pauses / total / max (ms) / full GCs | 7 / 3140.7 / 1185.8 / 0 |
| JVM live threads max | 68 |
| Thread states max | blocked: 1, new: 0, runnable: 20, terminated: 0, timed-waiting: 46, waiting: 22 |
| Tomcat threads busy max, 5 s samples / current max (of 200) | 28 / 36 |
| Hikari connections in use, time-averaged (Little's Law, of 10) | 0.954 |
| Hikari active, 5 s samples: avg / max | 1.20 / 10 |
| Hikari pending max | 20 |
| Hikari acquire mean / p99 / max (ms) | 50.110 / 1627.02 / 4196.48 |
| Hikari connection hold mean / p99 / max (ms) | 92.53 / 1765.23 / 4003.0 |
| Hikari timeouts | 0 |

## Containers (docker stats, 5 s samples; 100 % = one CPU)

| Container | CPU avg % | CPU max % | Memory (last) | Samples |
|---|---|---|---|---|
| 29-app-1 | 52.3 | 352.9 | 686.9MiB | 32 |
| 29-k6-run-51a945dcc964 | 10.4 | 70.8 | 47.86MiB | 32 |
| 29-postgres-1 | 19.7 | 128.8 | 376.1MiB | 32 |
| 29-prometheus-1 | 7.3 | 160.1 | 48.86MiB | 32 |

## PostgreSQL (5 s samples, max in window)

Connections active 1 · idle 10 · idle in transaction 2 · waiting locks 0 · total 10 (41 samples). Invariant violations: 0. Statement statistics: `db-stats.txt`.
