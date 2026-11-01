# Run 20261026T160127Z-43659e9

Mode: baseline · commit `43659e9f71` · analysis window 580 s of steady state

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
| 3075 | 5.06 | 5.00 | 1.013 | 10.0 | 10.4 | 14.7 | 17.0 | 23.4 | 172.2 | 0 |

| Endpoint | Samples | Mean | p50 | p95 | p99 | Max (ms) |
|---|---|---|---|---|---|---|
| `GET /api/events` | 1844 | 12.8 | 11.6 | 18.5 | 26.2 | 172.2 |
| `GET /api/events/{id}` | 917 | 4.3 | 4.0 | 6.3 | 9.9 | 74.8 |
| `POST /api/events/{id}/bookings` | 252 | 10.8 | 9.7 | 15.4 | 19.5 | 147.8 |
| `GET /api/bookings/{reference}` | 62 | 6.2 | 5.1 | 10.0 | 25.4 | 47.6 |

## Server side (Prometheus, same window)

| Metric | Value |
|---|---|
| Requests/s (server) | 5.06 |
| Server latency p50 / p95 / p99 (ms, histogram buckets) | 9.3 / 15.5 / 22.0 |
| HTTP statuses | 200: 2693, 201: 242 |
| Process CPU avg / max (% of the container's CPUs) | 3.0 / 6.5 |
| Requests in flight, time-averaged (Little's Law) | 0.045 |
| Heap used max (MB, of 512) | 326.5 |
| GC (G1, from gc.log): pauses / total / max (ms) / full GCs | 3 / 435.4 / 146.5 / 0 |
| JVM live threads max | 41 |
| Thread states max | blocked: 0, new: 0, runnable: 11, terminated: 0, timed-waiting: 9, waiting: 22 |
| Tomcat threads busy max, 5 s samples / current max (of 200) | 1 / 10 |
| Hikari connections in use, time-averaged (Little's Law, of 10) | 0.034 |
| Hikari active, 5 s samples: avg / max | 0.05 / 1 |
| Hikari pending max | 0 |
| Hikari acquire mean / p99 / max (ms) | 0.205 / 1.00 / 3.38 |
| Hikari connection hold mean / p99 / max (ms) | 6.15 / 17.21 / 169.0 |
| Hikari timeouts | 0 |

## Containers (docker stats, 5 s samples; 100 % = one CPU)

| Container | CPU avg % | CPU max % | Memory (last) | Samples |
|---|---|---|---|---|
| 29-app-1 | 5.7 | 23.5 | 658.4MiB | 74 |
| 29-k6-run-ccc828d3c8ca | 1.3 | 2.7 | 35.21MiB | 74 |
| 29-postgres-1 | 2.7 | 9.7 | 103MiB | 74 |
| 29-prometheus-1 | 0.3 | 1.2 | 37.88MiB | 74 |

## PostgreSQL (5 s samples, max in window)

Connections active 0 · idle 10 · idle in transaction 0 · waiting locks 0 · total 10 (102 samples). Invariant violations: 0. Statement statistics: `db-stats.txt`.
