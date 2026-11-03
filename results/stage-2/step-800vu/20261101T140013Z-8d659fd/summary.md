# Run 20261101T140013Z-8d659fd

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
| 24615 | 79.53 | 79.36 | 1.002 | 80.8 | 22.9 | 104.6 | 242.3 | 1891.5 | 5951.4 | 0 |

| Endpoint | Samples | Mean | p50 | p95 | p99 | Max (ms) |
|---|---|---|---|---|---|---|
| `GET /api/bookings/{reference}` | 499 | 103.2 | 6.9 | 225.5 | 3400.7 | 4518.9 |
| `GET /api/events` | 10981 | 96.2 | 32.6 | 292.8 | 1868.3 | 5951.4 |
| `GET /api/events/{id}` | 7439 | 57.3 | 5.0 | 107.7 | 1958.4 | 5789.1 |
| `GET /api/venues/{id}/events` | 3635 | 82.3 | 26.7 | 245.2 | 1595.5 | 4536.6 |
| `POST /api/events/{id}/bookings` | 2061 | 75.8 | 11.3 | 212.0 | 2247.8 | 4628.3 |

## Server side (Prometheus, same window)

| Metric | Value |
|---|---|
| Requests/s (server) | 79.53 |
| Server latency p50 / p95 / p99 (ms, histogram buckets) | 21.2 / 216.9 / 2079.4 |
| HTTP statuses | 200: 20379, 201: 1890 |
| Process CPU avg / max (% of the container's CPUs) | 48.8 / 100.0 |
| Requests in flight, time-averaged (Little's Law) | 6.376 |
| Heap used max (MB, of 512) | 364.2 |
| GC (G1, from gc.log): pauses / total / max (ms) / full GCs | 29 / 1050.2 / 279.1 / 0 |
| JVM live threads max | 214 |
| Thread states max | blocked: 1, new: 0, runnable: 21, terminated: 0, timed-waiting: 192, waiting: 12 |
| Tomcat threads busy max, 5 s samples / current max (of 200) | 162 / 182 |
| Hikari connections in use, time-averaged (Little's Law, of 10) | 2.434 |
| Hikari active, 5 s samples: avg / max | 2.93 / 10 |
| Hikari pending max | 151 |
| Hikari acquire mean / p99 / max (ms) | 46.935 / 1881.09 / 5800.79 |
| Hikari connection hold mean / p99 / max (ms) | 30.46 / 248.71 / 946.0 |
| Hikari timeouts | 0 |

## Containers (docker stats, 5 s samples; 100 % = one CPU)

| Container | CPU avg % | CPU max % | Memory (last) | Samples |
|---|---|---|---|---|
| 29-app-1 | 95.1 | 177.6 | 776.4MiB | 35 |
| 29-k6-run-a47b5fcd0159 | 18.0 | 66.4 | 284.8MiB | 35 |
| 29-postgres-1 | 62.4 | 148.8 | 383.8MiB | 35 |
| 29-prometheus-1 | 0.7 | 11.5 | 50.32MiB | 35 |

## PostgreSQL (5 s samples, max in window)

Connections active 2 · idle 10 · idle in transaction 10 · waiting locks 0 · total 10 (44 samples). Invariant violations: 0. Statement statistics: `db-stats.txt`.
