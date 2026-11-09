# Run 20261109T143826Z-dc288e1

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
| 12424 | 40.17 | 39.96 | 1.005 | 11.2 | 8.2 | 15.4 | 19.9 | 59.6 | 872.9 | 0 |

| Endpoint | Samples | Mean | p50 | p95 | p99 | Max (ms) |
|---|---|---|---|---|---|---|
| `GET /api/bookings/{reference}` | 271 | 8.1 | 5.1 | 15.1 | 36.4 | 335.6 |
| `GET /api/events` | 5513 | 12.8 | 9.6 | 21.3 | 58.8 | 872.9 |
| `GET /api/events/{id}` | 3768 | 7.6 | 4.6 | 11.3 | 37.7 | 816.9 |
| `GET /api/venues/{id}/events` | 1805 | 12.1 | 8.6 | 22.0 | 75.6 | 663.1 |
| `POST /api/events/{id}/bookings` | 1067 | 15.5 | 10.6 | 25.6 | 99.6 | 636.5 |

## Server side (Prometheus, same window)

| Metric | Value |
|---|---|
| Requests/s (server) | 40.17 |
| Server latency p50 / p95 / p99 (ms, histogram buckets) | 7.2 / 17.3 / 43.3 |
| HTTP statuses | 200: 10267, 201: 981 |
| Process CPU avg / max (% of the container's CPUs) | 16.2 / 52.5 |
| Requests in flight, time-averaged (Little's Law) | 0.351 |
| Heap used max (MB, of 512) | 336.6 |
| GC (G1, from gc.log): pauses / total / max (ms) / full GCs | 11 / 1516.8 / 571.8 / 0 |
| JVM live threads max | 56 |
| Thread states max | blocked: 0, new: 0, runnable: 12, terminated: 0, timed-waiting: 34, waiting: 22 |
| Tomcat threads busy max, 5 s samples / current max (of 200) | 2 / 24 |
| Hikari connections in use, time-averaged (Little's Law, of 10) | 0.266 |
| Hikari active, 5 s samples: avg / max | 0.27 / 2 |
| Hikari pending max | 0 |
| Hikari acquire mean / p99 / max (ms) | 0.169 / 1.00 / 146.83 |
| Hikari connection hold mean / p99 / max (ms) | 6.57 / 35.06 / 213.0 |
| Hikari timeouts | 0 |

## Containers (docker stats, 5 s samples; 100 % = one CPU)

| Container | CPU avg % | CPU max % | Memory (last) | Samples |
|---|---|---|---|---|
| 29-app-1 | 31.9 | 97.7 | 704.5MiB | 35 |
| 29-k6-run-d0eb99955c55 | 8.2 | 27.0 | 149.7MiB | 35 |
| 29-postgres-1 | 12.5 | 23.7 | 355.9MiB | 35 |
| 29-prometheus-1 | 0.4 | 1.7 | 26.33MiB | 35 |

## PostgreSQL (5 s samples, max in window)

Connections active 2 · idle 10 · idle in transaction 1 · waiting locks 0 · total 10 (48 samples). Invariant violations: 0. Statement statistics: `db-stats.txt`.
