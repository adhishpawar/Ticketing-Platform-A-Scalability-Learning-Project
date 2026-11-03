# Run 20261026T155746Z-43659e9-smoke

Mode: smoke · commit `43659e9f71` · analysis window 40 s of steady state

## Validity checks (not performance targets)

- PASS: unexpected_statuses_zero
- PASS: checks_all_passed
- FAIL: throughput_matches_model_within_10pct
- PASS: k6_cpu_max_below_70pct_of_2_cpus
- PASS: invariants_hold

## Client side (k6, steady scenario)

X = server-side requests/s inside the analysis window; prediction uses k6's mean response time R.

| k6 requests | Measured X (req/s) | Predicted N/(Z+R) | Ratio | Mean | p50 | p90 | p95 | p99 | Max (ms) | 409s |
|---|---|---|---|---|---|---|---|---|---|---|
| 347 | 4.37 | 4.99 | 0.876 | 14.8 | 13.8 | 23.0 | 29.3 | 55.8 | 80.9 | 0 |

| Endpoint | Samples | Mean | p50 | p95 | p99 | Max (ms) |
|---|---|---|---|---|---|---|
| `GET /api/events` | 214 | 18.7 | 16.5 | 32.9 | 60.1 | 80.9 |
| `GET /api/events/{id}` | 106 | 6.7 | 5.7 | 12.3 | 14.6 | 27.4 |
| `POST /api/events/{id}/bookings` | 22 | 15.0 | 14.4 | 27.3 | 28.2 | 28.3 |
| `GET /api/bookings/{reference}` | 5 | 14.8 | 13.9 | 27.0 | 29.0 | 29.4 |

## Server side (Prometheus, same window)

| Metric | Value |
|---|---|
| Requests/s (server) | 4.37 |
| Server latency p50 / p95 / p99 (ms, histogram buckets) | 13.3 / 22.0 / 27.4 |
| HTTP statuses | 200: 159, 201: 16 |
| Process CPU avg / max (% of the container's CPUs) | 4.7 / 7.8 |
| Requests in flight, time-averaged (Little's Law) | 0.054 |
| Heap used max (MB, of 512) | 216.5 |
| GC (G1, from gc.log): pauses / total / max (ms) / full GCs | 0 / 0.0 / 0.0 / 0 |
| JVM live threads max | 41 |
| Thread states max | blocked: 0, new: 0, runnable: 10, terminated: 0, timed-waiting: 9, waiting: 22 |
| Tomcat threads busy max, 5 s samples / current max (of 200) | 0 / 10 |
| Hikari connections in use, time-averaged (Little's Law, of 10) | 0.040 |
| Hikari active, 5 s samples: avg / max | 0.00 / 0 |
| Hikari pending max | 0 |
| Hikari acquire mean / p99 / max (ms) | 0.188 / 1.20 / 7.24 |
| Hikari connection hold mean / p99 / max (ms) | 8.32 / 21.95 / 768.0 |
| Hikari timeouts | 0 |

## Containers (docker stats, 5 s samples; 100 % = one CPU)

| Container | CPU avg % | CPU max % | Memory (last) | Samples |
|---|---|---|---|---|
| 29-app-1 | 13.0 | 36.3 | 540.2MiB | 5 |
| 29-k6-run-c901b7dd424f | 1.0 | 1.5 | 27.32MiB | 5 |
| 29-postgres-1 | 1.8 | 2.6 | 91.59MiB | 5 |
| 29-prometheus-1 | 0.3 | 0.3 | 51.15MiB | 5 |

## PostgreSQL (5 s samples, max in window)

Connections active 0 · idle 10 · idle in transaction 0 · waiting locks 0 · total 10 (7 samples). Invariant violations: 0. Statement statistics: `db-stats.txt`.
