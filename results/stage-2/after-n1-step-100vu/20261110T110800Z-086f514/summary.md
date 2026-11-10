# Run 20261110T110800Z-086f514

Mode: baseline · commit `086f514d7b` · analysis window 280 s of steady state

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
| 3047 | 9.83 | 9.90 | 0.993 | 103.0 | 18.9 | 149.2 | 376.1 | 2361.9 | 5925.7 | 0 |

| Endpoint | Samples | Mean | p50 | p95 | p99 | Max (ms) |
|---|---|---|---|---|---|---|
| `GET /api/bookings/{reference}` | 74 | 137.8 | 15.4 | 611.3 | 1486.7 | 2999.9 |
| `GET /api/events` | 1392 | 113.3 | 21.2 | 408.9 | 2622.9 | 5925.7 |
| `GET /api/events/{id}` | 882 | 68.5 | 10.6 | 187.6 | 1325.0 | 4099.2 |
| `GET /api/venues/{id}/events` | 439 | 112.7 | 24.2 | 371.9 | 2134.9 | 4662.7 |
| `POST /api/events/{id}/bookings` | 260 | 138.9 | 31.6 | 619.4 | 1482.0 | 5003.9 |

## Server side (Prometheus, same window)

| Metric | Value |
|---|---|
| Requests/s (server) | 9.83 |
| Server latency p50 / p95 / p99 (ms, histogram buckets) | 17.2 / 262.2 / 876.2 |
| HTTP statuses | 200: 2523, 201: 230 |
| Process CPU avg / max (% of the container's CPUs) | 27.3 / 100.0 |
| Requests in flight, time-averaged (Little's Law) | 0.736 |
| Heap used max (MB, of 512) | 337.0 |
| GC (G1, from gc.log): pauses / total / max (ms) / full GCs | 5 / 1715.7 / 1019.5 / 0 |
| JVM live threads max | 59 |
| Thread states max | blocked: 0, new: 0, runnable: 23, terminated: 0, timed-waiting: 36, waiting: 22 |
| Tomcat threads busy max, 5 s samples / current max (of 200) | 20 / 27 |
| Hikari connections in use, time-averaged (Little's Law, of 10) | 0.461 |
| Hikari active, 5 s samples: avg / max | 0.59 / 10 |
| Hikari pending max | 3 |
| Hikari acquire mean / p99 / max (ms) | 4.343 / 63.29 / 4948.87 |
| Hikari connection hold mean / p99 / max (ms) | 45.20 / 581.07 / 3224.0 |
| Hikari timeouts | 0 |

## Containers (docker stats, 5 s samples; 100 % = one CPU)

| Container | CPU avg % | CPU max % | Memory (last) | Samples |
|---|---|---|---|---|
| 29-app-1 | 62.7 | 526.6 | 667.9MiB | 31 |
| 29-k6-run-eaa0ccd70c3c | 8.1 | 59.1 | 48.38MiB | 31 |
| 29-postgres-1 | 16.4 | 136.0 | 258.2MiB | 31 |
| 29-prometheus-1 | 0.6 | 3.5 | 27.66MiB | 31 |

## PostgreSQL (5 s samples, max in window)

Connections active 1 · idle 10 · idle in transaction 1 · waiting locks 0 · total 10 (40 samples). Invariant violations: 0. Statement statistics: `db-stats.txt`.
