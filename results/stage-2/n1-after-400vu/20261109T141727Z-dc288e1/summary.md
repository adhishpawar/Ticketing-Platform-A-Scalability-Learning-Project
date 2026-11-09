# Run 20261109T141727Z-dc288e1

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
| 12524 | 40.22 | 39.96 | 1.007 | 11.0 | 7.1 | 13.5 | 19.2 | 99.1 | 922.4 | 0 |

| Endpoint | Samples | Mean | p50 | p95 | p99 | Max (ms) |
|---|---|---|---|---|---|---|
| `GET /api/bookings/{reference}` | 275 | 17.5 | 5.8 | 82.2 | 291.9 | 646.5 |
| `GET /api/events` | 5562 | 12.0 | 8.1 | 21.0 | 84.6 | 737.6 |
| `GET /api/events/{id}` | 3800 | 7.2 | 3.9 | 10.7 | 42.3 | 628.6 |
| `GET /api/venues/{id}/events` | 1816 | 10.2 | 7.0 | 17.1 | 69.9 | 616.3 |
| `POST /api/events/{id}/bookings` | 1071 | 19.2 | 9.6 | 64.4 | 158.9 | 922.4 |

## Server side (Prometheus, same window)

| Metric | Value |
|---|---|
| Requests/s (server) | 40.22 |
| Server latency p50 / p95 / p99 (ms, histogram buckets) | 6.2 / 15.6 / 50.8 |
| HTTP statuses | 200: 10296, 201: 966 |
| Process CPU avg / max (% of the container's CPUs) | 14.9 / 49.8 |
| Requests in flight, time-averaged (Little's Law) | 0.318 |
| Heap used max (MB, of 512) | 353.6 |
| GC (G1, from gc.log): pauses / total / max (ms) / full GCs | 13 / 1175.5 / 656.5 / 0 |
| JVM live threads max | 59 |
| Thread states max | blocked: 1, new: 0, runnable: 13, terminated: 0, timed-waiting: 37, waiting: 12 |
| Tomcat threads busy max, 5 s samples / current max (of 200) | 3 / 27 |
| Hikari connections in use, time-averaged (Little's Law, of 10) | 0.244 |
| Hikari active, 5 s samples: avg / max | 0.36 / 3 |
| Hikari pending max | 0 |
| Hikari acquire mean / p99 / max (ms) | 0.088 / 1.00 / 113.96 |
| Hikari connection hold mean / p99 / max (ms) | 6.01 / 42.70 / 918.0 |
| Hikari timeouts | 0 |

## Containers (docker stats, 5 s samples; 100 % = one CPU)

| Container | CPU avg % | CPU max % | Memory (last) | Samples |
|---|---|---|---|---|
| 29-app-1 | 26.9 | 65.0 | 702.9MiB | 36 |
| 29-k6-run-8518eb70493a | 6.6 | 21.9 | 150.7MiB | 36 |
| 29-postgres-1 | 12.0 | 63.3 | 353.8MiB | 36 |
| 29-prometheus-1 | 0.3 | 1.1 | 23.77MiB | 36 |

## PostgreSQL (5 s samples, max in window)

Connections active 0 · idle 10 · idle in transaction 2 · waiting locks 0 · total 10 (48 samples). Invariant violations: 0. Statement statistics: `db-stats.txt`.
