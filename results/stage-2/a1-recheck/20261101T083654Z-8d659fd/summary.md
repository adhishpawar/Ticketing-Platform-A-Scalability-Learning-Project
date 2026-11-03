# Run 20261101T083654Z-8d659fd

Mode: baseline · commit `8d659fdf40` · analysis window 580 s of steady state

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
| 3097 | 5.11 | 4.99 | 1.023 | 11.6 | 11.7 | 16.3 | 19.0 | 29.0 | 369.5 | 0 |

| Endpoint | Samples | Mean | p50 | p95 | p99 | Max (ms) |
|---|---|---|---|---|---|---|
| `GET /api/bookings/{reference}` | 61 | 6.3 | 5.3 | 10.7 | 15.6 | 21.5 |
| `GET /api/events` | 1862 | 14.6 | 12.8 | 20.1 | 31.2 | 369.5 |
| `GET /api/events/{id}` | 915 | 5.0 | 4.2 | 7.0 | 11.4 | 274.3 |
| `POST /api/events/{id}/bookings` | 259 | 15.2 | 12.2 | 22.7 | 103.5 | 189.9 |

## Server side (Prometheus, same window)

| Metric | Value |
|---|---|
| Requests/s (server) | 5.11 |
| Server latency p50 / p95 / p99 (ms, histogram buckets) | 10.6 / 18.3 / 26.9 |
| HTTP statuses | 200: 2716, 201: 247 |
| Process CPU avg / max (% of the container's CPUs) | 3.4 / 12.2 |
| Requests in flight, time-averaged (Little's Law) | 0.052 |
| Heap used max (MB, of 512) | 340.0 |
| GC (G1, from gc.log): pauses / total / max (ms) / full GCs | 3 / 608.5 / 340.0 / 0 |
| JVM live threads max | 41 |
| Thread states max | blocked: 0, new: 0, runnable: 12, terminated: 0, timed-waiting: 9, waiting: 22 |
| Tomcat threads busy max, 5 s samples / current max (of 200) | 1 / 10 |
| Hikari connections in use, time-averaged (Little's Law, of 10) | 0.040 |
| Hikari active, 5 s samples: avg / max | 0.05 / 2 |
| Hikari pending max | 0 |
| Hikari acquire mean / p99 / max (ms) | 0.153 / 1.00 / 20.05 |
| Hikari connection hold mean / p99 / max (ms) | 7.29 / 21.78 / 358.0 |
| Hikari timeouts | 0 |

## Containers (docker stats, 5 s samples; 100 % = one CPU)

| Container | CPU avg % | CPU max % | Memory (last) | Samples |
|---|---|---|---|---|
| 29-app-1 | 6.9 | 29.1 | 683.6MiB | 74 |
| 29-k6-run-606a395688da | 1.1 | 2.4 | 31.32MiB | 74 |
| 29-postgres-1 | 2.8 | 10.6 | 315.2MiB | 74 |
| 29-prometheus-1 | 0.4 | 6.3 | 70.78MiB | 74 |

## PostgreSQL (5 s samples, max in window)

Connections active 0 · idle 10 · idle in transaction 0 · waiting locks 0 · total 10 (101 samples). Invariant violations: 0. Statement statistics: `db-stats.txt`.
